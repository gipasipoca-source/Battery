package it.valori.batteria;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Chiede a GitHub l'ultima Release dell'app. Parte solo quando lo chiede l'utente o all'apertura dell'app (vedi Updates).
 * Non manda niente del telefono: una sola richiesta GET, senza dati e con uno User-Agent generico.
 */
final class UpdateChecker {
    private static final String API = "https://api.github.com/repos/" + UpdateRules.OWNER_REPO + "/releases/latest";
    private static final int TIMEOUT_MS = 5000, MAX_BYTES = 1 << 20;

    private UpdateChecker() {
    }

    /** Quanto testo delle note si tiene (campo body): bastano poche migliaia di caratteri, il resto non si mostra. */
    private static final int MAX_NOTES = 8000;

    /**
     * Legge tag_name, html_url, published_at, body e gli assets dell'ultima Release.
     * Se GitHub non risponde, risponde con un errore (anche il limite di richieste) o la risposta è vuota o non valida,
     * lancia un'eccezione: chi chiama la tratta come "controllo fallito".
     */
    static ReleaseInfo fetch() throws IOException, JSONException {
        JSONObject o = new JSONObject(get(API, true));
        String version = UpdateRules.clean(o.optString("tag_name", ""));
        if (version == null) throw new IOException("tag_name non valido");
        List<String> apks = new ArrayList<>();
        List<Long> sizes = new ArrayList<>();
        JSONArray assets = o.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a != null && a.optString("name", "").toLowerCase(Locale.ROOT).endsWith(".apk")) {
                    apks.add(a.optString("browser_download_url", ""));
                    sizes.add(a.optLong("size", 0));
                }
            }
        }
        String published = o.optString("published_at", "");
        if (published.length() > 40) published = "";
        String html = o.optString("html_url", "");
        String target = UpdateRules.downloadTarget(apks, html);
        long size = 0;
        for (int i = 0; i < apks.size(); i++) if (apks.get(i).equals(target)) size = sizes.get(i);
        String notes = o.isNull("body") ? "" : o.optString("body", "");
        if (notes.length() > MAX_NOTES) notes = notes.substring(0, MAX_NOTES);
        return new ReleaseInfo(version, target, UpdateRules.isReleasePage(html) ? html : UpdateRules.RELEASES_PAGE,
                published, notes, size);
    }

    private static String get(String address, boolean mayRedirect) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        try {
            c.setConnectTimeout(TIMEOUT_MS);
            c.setReadTimeout(TIMEOUT_MS);
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            // Generico: niente versione dell'app, modello del telefono o versione di Android (GitHub vuole uno User-Agent).
            c.setRequestProperty("User-Agent", "Battery-Update-Check");
            c.setRequestProperty("Accept", "application/vnd.github+json");
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 307 || code == 308) {
                // Se il repository cambia nome GitHub rimanda alla nuova API: si segue solo verso api.github.com, una volta.
                String to = c.getHeaderField("Location");
                if (mayRedirect && to != null && to.startsWith("https://api.github.com/")) return get(to, false);
                throw new IOException("reindirizzamento non ammesso");
            }
            if (code != 200) throw new IOException("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_BYTES) throw new IOException("risposta troppo grande");
                }
                String body = out.toString(StandardCharsets.UTF_8.name());
                if (body.trim().isEmpty()) throw new IOException("risposta vuota");
                return body;
            }
        } finally {
            c.disconnect();
        }
    }
}
