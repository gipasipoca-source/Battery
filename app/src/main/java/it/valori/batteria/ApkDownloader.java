package it.valori.batteria;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;

/**
 * Scarica un file (l'APK di una Release) in un file locale, in Java puro: solo HttpURLConnection, senza classi di Android.
 *
 * - Segue al massimo 5 reindirizzamenti e solo verso indirizzi che "Allow" accetta (GitHub e la sua rete di file).
 * - Scrive in "file.part" e lo rinomina solo a download completo e controllato; in caso di errore o annullamento il .part si cancella.
 * - Ogni errore ha un tipo (Failure.kind): network (rete assente o interrotta), space (spazio finito), rate (limite di richieste
 *   di GitHub), missing (file non trovato), corrupt (file vuoto, troppo grande o di dimensione diversa da quella dichiarata),
 *   cancelled (annullato dall'utente), other.
 */
final class ApkDownloader {
    interface Allow {
        boolean ok(String url, boolean first);
    }

    interface Progress {
        void on(long done, long total);
    }

    static final class Failure extends Exception {
        final String kind;

        Failure(String kind, String message) {
            super(message);
            this.kind = kind;
        }
    }

    /** Oltre questa dimensione non è l'APK di questa app: si rifiuta. */
    static final long MAX_BYTES = 200L << 20;
    /** Spazio libero da lasciare oltre al file. */
    static final long SPACE_MARGIN = 8L << 20;
    private static final int MAX_REDIRECTS = 5;

    private volatile boolean cancelled;
    private volatile HttpURLConnection conn;

    /** Ferma lo scaricamento in corso (anche se è bloccato in attesa di dati). */
    void cancel() {
        cancelled = true;
        HttpURLConnection c = conn;
        if (c != null) c.disconnect();
    }

    /**
     * @param expected  dimensione dichiarata dell'asset da GitHub (0 se non nota)
     * @param freeSpace spazio libero nella cartella di destinazione (Long.MAX_VALUE se non noto)
     * @return byte scritti in dest
     */
    long download(String url, File dest, long expected, long freeSpace, int timeoutMs, String userAgent,
                  Allow allow, Progress progress) throws Failure {
        File part = new File(dest.getPath() + ".part");
        try {
            long n = run(url, dest, part, expected, freeSpace, timeoutMs, userAgent, allow, progress);
            return n;
        } catch (Failure f) {
            part.delete();
            throw f;
        } catch (RuntimeException e) {
            part.delete();
            throw new Failure("other", String.valueOf(e));
        } finally {
            conn = null;
        }
    }

    private long run(String url, File dest, File part, long expected, long freeSpace, int timeoutMs, String ua,
                     Allow allow, Progress progress) throws Failure {
        String cur = url;
        HttpURLConnection c = null;
        for (int hop = 0; ; hop++) {
            if (cancelled) throw new Failure("cancelled", "annullato");
            if (hop > MAX_REDIRECTS) throw new Failure("other", "troppi reindirizzamenti");
            if (!allow.ok(cur, hop == 0)) throw new Failure("other", "indirizzo non ammesso");
            int code;
            try {
                c = (HttpURLConnection) new URL(cur).openConnection();
                conn = c;
                c.setConnectTimeout(timeoutMs);
                c.setReadTimeout(timeoutMs);
                c.setUseCaches(false);
                c.setInstanceFollowRedirects(false);
                c.setRequestProperty("User-Agent", ua);
                c.setRequestProperty("Accept", "application/octet-stream");
                // Senza compressione: la lunghezza dichiarata è quella vera e si può riconoscere un file tagliato.
                c.setRequestProperty("Accept-Encoding", "identity");
                code = c.getResponseCode();
            } catch (IOException e) {
                if (c != null) c.disconnect();
                throw new Failure(cancelled ? "cancelled" : "network", String.valueOf(e));
            } catch (ClassCastException e) {
                throw new Failure("other", "non è HTTP");
            }
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new Failure("other", "reindirizzamento senza indirizzo");
                try {
                    cur = new URL(new URL(cur), loc).toString();
                } catch (MalformedURLException e) {
                    throw new Failure("other", "indirizzo non valido");
                }
                continue;
            }
            if (code != 200) {
                c.disconnect();
                if (code == 403 || code == 429) throw new Failure("rate", "HTTP " + code);
                if (code == 404 || code == 410) throw new Failure("missing", "HTTP " + code);
                throw new Failure(code >= 500 ? "network" : "other", "HTTP " + code);
            }
            break;
        }
        try {
            long length = c.getContentLengthLong();
            if (length > MAX_BYTES || expected > MAX_BYTES) throw new Failure("corrupt", "file troppo grande");
            if (length > 0 && expected > 0 && length != expected) throw new Failure("corrupt", "dimensione diversa da quella dichiarata");
            long need = length > 0 ? length : expected;
            if (need > 0 && freeSpace != Long.MAX_VALUE && freeSpace < need + SPACE_MARGIN) throw new Failure("space", "spazio insufficiente");
            long done = 0;
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[16384];
                while (true) {
                    if (cancelled) throw new Failure("cancelled", "annullato");
                    int r;
                    try {
                        r = in.read(buf);
                    } catch (IOException e) {
                        throw new Failure(cancelled ? "cancelled" : "network", String.valueOf(e));
                    }
                    if (r < 0) break;
                    try {
                        out.write(buf, 0, r);
                    } catch (IOException e) {
                        throw new Failure(noSpace(e) ? "space" : "other", String.valueOf(e));
                    }
                    done += r;
                    if (done > MAX_BYTES) throw new Failure("corrupt", "file troppo grande");
                    if (progress != null) progress.on(done, need);
                }
                try {
                    out.flush();
                } catch (IOException e) {
                    throw new Failure(noSpace(e) ? "space" : "other", String.valueOf(e));
                }
            } catch (IOException e) {
                // Apertura del file di destinazione o chiusura dei flussi.
                throw new Failure(noSpace(e) ? "space" : cancelled ? "cancelled" : "other", String.valueOf(e));
            }
            if (cancelled) throw new Failure("cancelled", "annullato");
            if (done == 0) throw new Failure("corrupt", "file vuoto");
            if (length > 0 && done != length) throw new Failure("network", "file incompleto");
            if (expected > 0 && done != expected) throw new Failure(done < expected ? "network" : "corrupt", "dimensione diversa da quella dichiarata");
            if (dest.exists() && !dest.delete()) throw new Failure("other", "non riesco a sostituire il file");
            if (!part.renameTo(dest)) throw new Failure("other", "non riesco a salvare il file");
            return done;
        } finally {
            c.disconnect();
        }
    }

    private static boolean noSpace(IOException e) {
        String m = String.valueOf(e.getMessage()).toLowerCase();
        return m.contains("enospc") || m.contains("no space left") || m.contains("disk full") || m.contains("quota");
    }
}
