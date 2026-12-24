package it.valori.batteria;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.net.Uri;
import android.provider.Settings;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Scarica l'aggiornamento (APK della Release) nella cache interna dell'app e avvia l'installazione di Android.
 *
 * Stati: idle (niente), downloading (con la percentuale), ready (scaricato e controllato, si può installare),
 * perm (scaricato, ma Android chiede prima di permettere a Battery di installare app), error (con il tipo di errore:
 * network, space, rate, missing, corrupt, old, signature, other). Lo stato è in memoria e resta anche se la schermata
 * viene ricreata; se il processo muore il file scaricato si cancella (vedi cleanup) e si ricomincia.
 * Lo scaricamento vero è in ApkDownloader (Java puro, provato a parte).
 */
final class Installer {
    private static final String UA = "Battery-Update-Check";
    private static final int TIMEOUT_MS = 10000;

    interface Listener {
        /** Lo stato è cambiato (full) oppure è cambiata solo la percentuale. */
        void changed(boolean full);

        /** Scaricato e controllato: se l'app è in primo piano può partire l'installazione. */
        void launch();
    }

    private static String state = "idle", err = "", version = "";
    private static int pct, fails;
    private static ApkDownloader current;
    private static Listener listener;
    private static long lastPush;
    // Un solo scaricamento per volta, in un thread che non blocca la chiusura del processo.
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "apk-download");
        t.setDaemon(true);
        return t;
    });

    private Installer() {
    }

    static synchronized void setListener(Listener l) {
        listener = l;
    }

    static synchronized void clearListener(Listener l) {
        if (listener == l) listener = null;
    }

    private static File dir(Context c) {
        return new File(c.getCacheDir(), ApkProvider.DIR);
    }

    static File file(Context c) {
        return new File(dir(c), ApkProvider.FILE);
    }

    private static void clear(Context c) {
        File[] files = dir(c).listFiles();
        if (files != null) for (File f : files) f.delete();
    }

    /** All'apertura dell'app: se non c'è uno scaricamento attivo, i file di una sessione precedente (anche già installati) si cancellano. */
    static void cleanup(Context c) {
        synchronized (Installer.class) {
            if (state.equals("downloading") || state.equals("ready") || state.equals("perm")) return;
        }
        clear(c.getApplicationContext());
    }

    /** Stato in JSON per la pagina: s, pct (0-100), err (tipo di errore), fails (errori di fila per questa versione), v. */
    static synchronized String json() {
        return "{\"s\":" + UpdateFlow.q(state) + ",\"pct\":" + pct + ",\"err\":" + UpdateFlow.q(err)
                + ",\"fails\":" + fails + ",\"v\":" + UpdateFlow.q(version) + "}";
    }

    private static void notifyChanged(boolean full) {
        Listener l;
        synchronized (Installer.class) {
            l = listener;
        }
        if (l != null) l.changed(full);
    }

    /** Avvia lo scaricamento. L'indirizzo deve essere l'APK di questo repository (stesse verifiche del controllo aggiornamenti). */
    static void start(Context c, String ver, String url, long size) {
        final Context app = c.getApplicationContext();
        final ApkDownloader d;
        synchronized (Installer.class) {
            if (state.equals("downloading")) return;
            if (!ver.equals(version)) fails = 0;
            version = ver;
            if (!UpdateRules.isApkDownload(url) || !UpdateRules.isNewer(ver, BuildConfig.VERSION_NAME)) {
                fail("missing");
                return;
            }
            clear(app);
            d = new ApkDownloader();
            current = d;
            state = "downloading";
            pct = 0;
            err = "";
        }
        notifyChanged(true);
        try {
            POOL.execute(() -> run(app, d, ver, url, size));
        } catch (RuntimeException e) {
            synchronized (Installer.class) {
                if (current == d) fail("other");
            }
        }
    }

    private static void fail(String kind) {
        synchronized (Installer.class) {
            state = "error";
            err = kind;
            pct = 0;
            current = null;
            fails++;
        }
        notifyChanged(true);
    }

    private static void run(Context app, ApkDownloader d, String ver, String url, long size) {
        File dest = file(app);
        try {
            File dir = dir(app);
            if (!dir.isDirectory() && !dir.mkdirs()) throw new ApkDownloader.Failure("other", "cartella non creata");
            long free = dir.getUsableSpace();
            d.download(url, dest, size, free > 0 ? free : Long.MAX_VALUE, TIMEOUT_MS, UA,
                    UpdateRules::isAllowedDownloadStep, (done, total) -> progress(d, done, total));
            String bad = verify(app, dest);
            if (bad != null) throw new ApkDownloader.Failure(bad, "controllo del file");
            synchronized (Installer.class) {
                if (current != d) {
                    // Annullato nel frattempo.
                    dest.delete();
                    return;
                }
                state = "ready";
                err = "";
                pct = 100;
                fails = 0;
            }
            notifyChanged(true);
            Listener l;
            synchronized (Installer.class) {
                l = listener;
            }
            if (l != null) l.launch();
        } catch (ApkDownloader.Failure f) {
            dest.delete();
            synchronized (Installer.class) {
                if (current != d) return;
            }
            fail(f.kind);
        } catch (RuntimeException e) {
            dest.delete();
            synchronized (Installer.class) {
                if (current != d) return;
            }
            fail("other");
        }
    }

    private static void progress(ApkDownloader d, long done, long total) {
        int p = total > 0 ? (int) Math.min(100, done * 100 / total) : 0;
        long now = System.currentTimeMillis();
        synchronized (Installer.class) {
            if (current != d || p == pct && p < 100) return;
            pct = p;
            if (now - lastPush < 150 && p < 100) return;
            lastPush = now;
        }
        notifyChanged(false);
    }

    /** Annulla lo scaricamento o l'installazione e torna allo stato iniziale (si può ripartire con start). */
    static void cancel(Context c) {
        ApkDownloader d;
        synchronized (Installer.class) {
            d = current;
            current = null;
            state = "idle";
            err = "";
            pct = 0;
        }
        if (d != null) d.cancel();
        clear(c.getApplicationContext());
        notifyChanged(true);
    }

    /** Controlli sul file scaricato prima di passarlo ad Android: null se va bene, altrimenti il tipo di errore. */
    private static String verify(Context c, File f) {
        if (!f.isFile() || f.length() == 0) return "corrupt";
        PackageManager pm = c.getPackageManager();
        PackageInfo n = pm.getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (n == null || !c.getPackageName().equals(n.packageName)) return "corrupt";
        if (n.getLongVersionCode() <= BuildConfig.VERSION_CODE) return "old";
        try {
            PackageInfo cur = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            Set<String> a = signers(n), b = signers(cur);
            if (!a.isEmpty() && !b.isEmpty()) {
                // Va bene se almeno un certificato è in comune. Se Android non ci dà i certificati non si blocca niente: decide lui.
                boolean common = false;
                for (String s : a) if (b.contains(s)) common = true;
                if (!common) return "signature";
            }
        } catch (Exception ignored) {
            // non si riesce a confrontare le firme: decide l'installatore di Android
        }
        return null;
    }

    private static Set<String> signers(PackageInfo p) {
        Set<String> out = new HashSet<>();
        SigningInfo si = p.signingInfo;
        if (si == null) return out;
        Signature[] now = si.getApkContentsSigners();
        if (now != null) for (Signature s : now) out.add(s.toCharsString());
        if (!si.hasMultipleSigners()) {
            Signature[] all = si.getSigningCertificateHistory();
            if (all != null) for (Signature s : all) out.add(s.toCharsString());
        }
        return out;
    }

    /** Avvia l'installazione di Android (thread principale). Senza il permesso "Installa app sconosciute" passa allo stato perm. */
    static void install(Activity a) {
        synchronized (Installer.class) {
            if (!state.equals("ready") && !state.equals("perm")) return;
        }
        File f = file(a);
        if (!f.isFile() || f.length() == 0) {
            fail("corrupt");
            return;
        }
        if (!a.getPackageManager().canRequestPackageInstalls()) {
            boolean changed;
            synchronized (Installer.class) {
                changed = !state.equals("perm");
                state = "perm";
            }
            if (changed) notifyChanged(true);
            return;
        }
        boolean changed;
        synchronized (Installer.class) {
            changed = !state.equals("ready");
            state = "ready";
        }
        if (changed) notifyChanged(true);
        try {
            Intent i = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(ApkProvider.uri(a), ApkProvider.MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(i);
        } catch (RuntimeException e) {
            fail("other");
        }
    }

    /** Apre la schermata di Android dove si permette a Battery di installare app. */
    static void openSettings(Activity a) {
        try {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
        } catch (RuntimeException e) {
            try {
                a.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            } catch (RuntimeException ignored) {
                // nessuna schermata disponibile
            }
        }
    }

    /** Al ritorno nell'app: se nel frattempo il permesso è stato concesso e l'APK è già scaricato, si può continuare senza riscaricare. */
    static void onResume(Activity a) {
        boolean changed = false;
        synchronized (Installer.class) {
            if (state.equals("perm") && a.getPackageManager().canRequestPackageInstalls()) {
                state = "ready";
                changed = true;
            }
        }
        if (changed) notifyChanged(true);
    }
}
