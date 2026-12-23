package it.valori.batteria;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Stato del controllo aggiornamenti (Dettagli > Aggiornamenti) e regole su quando controllare.
 *
 * Automatico: acceso di default, spegnibile; solo all'apertura dell'app, al massimo una volta ogni 24 ore. Il tentativo
 * si registra subito, anche se poi fallisce, così non si riprova a ogni apertura; se fallisce non si mostra niente.
 * Manuale: sempre, anche con l'automatico spento e anche se l'ultimo tentativo è recente.
 */
final class Updates {
    private static final String PREFS = "updates";
    private static final long DAY = 24L * 60 * 60 * 1000;

    // Solo in memoria: un controllo in corso, l'errore dell'ultimo controllo manuale, l'avviso da mostrare.
    private static boolean checking, error;
    private static String pendingNotice = "";

    private Updates() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean auto(Context c) {
        return prefs(c).getBoolean("auto", true);
    }

    static void setAuto(Context c, boolean on) {
        prefs(c).edit().putBoolean("auto", on).apply();
    }

    /** Prova ad avviare un controllo. Falso se ce n'è già uno o, per l'automatico, se è spento o l'ultimo tentativo è di meno di 24 ore fa. */
    static synchronized boolean begin(Context c, boolean manual) {
        if (checking) return false;
        SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis();
        if (!manual) {
            if (!p.getBoolean("auto", true)) return false;
            long last = p.getLong("attempt", 0);
            // Un orologio spostato indietro (last nel futuro) non blocca per sempre i controlli.
            if (last > 0 && now >= last && now - last < DAY) return false;
        }
        p.edit().putLong("attempt", now).apply();
        checking = true;
        if (manual) error = false;
        return true;
    }

    /** Registra l'esito di un controllo. "release" nullo = fallito: l'automatico non mostra niente, il manuale mostra l'errore. */
    static synchronized void finish(Context c, UpdateChecker.Release release, boolean manual) {
        checking = false;
        if (release == null) {
            if (manual) error = true;
            return;
        }
        error = false;
        SharedPreferences p = prefs(c);
        p.edit().putLong("checked", System.currentTimeMillis()).putString("latest", release.version)
                .putString("target", release.target).putString("published", release.published).apply();
        if (UpdateRules.isNewer(release.version, BuildConfig.VERSION_NAME)) {
            if (manual) {
                // Chi cerca a mano lo vede già nella scheda: l'avviso per questa versione non serve più.
                p.edit().putString("notified", release.version).apply();
            } else if (!release.version.equals(p.getString("notified", ""))) {
                pendingNotice = release.version;
            }
        }
    }

    /** Dopo un errore di avvio (es. nessun thread libero) si toglie lo stato "in corso" senza mostrare niente. */
    static synchronized void abort() {
        checking = false;
    }

    /** L'avviso è stato mostrato: da ora non si ripete per questa versione, anche se viene rimandato. */
    static synchronized void noticeShown(Context c, String version) {
        if (!version.isEmpty() && version.equals(pendingNotice)) {
            pendingNotice = "";
            prefs(c).edit().putString("notified", version).apply();
        }
    }

    /** Cosa aprire per scaricare l'aggiornamento: sempre un indirizzo di questo repository su GitHub. */
    static String target(Context c) {
        String t = prefs(c).getString("target", "");
        return UpdateRules.isApkDownload(t) || UpdateRules.isReleasePage(t) ? t : UpdateRules.RELEASES_PAGE;
    }

    /**
     * Stato per la pagina. status: none (mai controllato), uptodate, available, error.
     * "available" si ricalcola ogni volta: se nel frattempo l'app è stata aggiornata torna "uptodate".
     */
    static synchronized JSONObject state(Context c) throws JSONException {
        SharedPreferences p = prefs(c);
        long checked = p.getLong("checked", 0);
        String latest = p.getString("latest", "");
        String status = error ? "error" : checked == 0 ? "none"
                : UpdateRules.isNewer(latest, BuildConfig.VERSION_NAME) ? "available" : "uptodate";
        return new JSONObject()
                .put("version", BuildConfig.VERSION_NAME)
                .put("auto", p.getBoolean("auto", true))
                .put("checking", checking)
                .put("status", status)
                .put("latest", latest)
                .put("published", p.getString("published", ""))
                .put("checked", checked)
                .put("notice", pendingNotice);
    }
}
