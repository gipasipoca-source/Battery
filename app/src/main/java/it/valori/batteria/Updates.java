package it.valori.batteria;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;

/**
 * Aggiornamenti e novità sul telefono: le regole stanno in UpdateFlow (Java puro, provato a parte), qui ci sono solo
 * le preferenze (file "updates") e l'orologio. Tutto passa da un solo oggetto, così l'app vede uno stato solo.
 */
final class Updates {
    private static final String PREFS = "updates";
    private static UpdateFlow flow;

    private Updates() {
    }

    /** Le preferenze come memoria di UpdateFlow. */
    private static final class Prefs implements UpdateFlow.KV {
        private final SharedPreferences p;

        Prefs(SharedPreferences p) {
            this.p = p;
        }

        @Override public long getLong(String k, long d) { return p.getLong(k, d); }
        @Override public String getString(String k, String d) { return p.getString(k, d); }
        @Override public boolean getBoolean(String k, boolean d) { return p.getBoolean(k, d); }
        @Override public void putLong(String k, long v) { p.edit().putLong(k, v).apply(); }
        @Override public void putString(String k, String v) { p.edit().putString(k, v).apply(); }
        @Override public void putBoolean(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    }

    private static synchronized UpdateFlow flow(Context c) {
        if (flow == null) {
            Context app = c.getApplicationContext();
            boolean fresh = true;
            try {
                // Prima installazione: l'orario della prima installazione e dell'ultimo aggiornamento coincidono.
                PackageInfo i = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
                fresh = WhatsNew.isFresh(i.firstInstallTime, i.lastUpdateTime);
            } catch (Exception ignored) {
                // non si riesce a saperlo: meglio non disturbare con una finestra
            }
            flow = new UpdateFlow(new Prefs(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)),
                    BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, fresh);
        }
        return flow;
    }

    static boolean auto(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("auto", true);
    }

    static void setAuto(Context c, boolean on) {
        flow(c).setAuto(on);
    }

    /** Prova ad avviare un controllo (regole in UpdateFlow.begin). */
    static boolean begin(Context c, boolean manual) {
        return flow(c).begin(manual, System.currentTimeMillis());
    }

    static void finish(Context c, ReleaseInfo release, boolean manual) {
        flow(c).finish(release, manual, System.currentTimeMillis());
    }

    static void abort(Context c) {
        flow(c).abort();
    }

    /** La finestra di avviso è stata mostrata o rimandata: per 24 ore non si ripete per questa versione. */
    static void noticeShown(Context c, String version) {
        flow(c).noticeShown(version, System.currentTimeMillis());
    }

    static void newsShown(Context c) {
        flow(c).newsShown();
    }

    static void newsRead(Context c) {
        flow(c).markNewsRead();
    }

    static void hide(Context c, String kind) {
        flow(c).hide(kind);
    }

    static void endSession(Context c) {
        flow(c).endSession();
    }

    static String latest(Context c) {
        return flow(c).latest();
    }

    /** L'APK da scaricare: sempre un file di questo repository su GitHub, altrimenti stringa vuota. */
    static String apkUrl(Context c) {
        return flow(c).apkUrl();
    }

    static long apkSize(Context c) {
        return flow(c).apkSize();
    }

    /** La pagina della Release, solo come ripiego: sempre un indirizzo di questo repository su github.com. */
    static String page(Context c) {
        return flow(c).page();
    }

    /** Stato per la pagina, in JSON (vedi UpdateFlow.stateJson), compreso l'avanzamento dello scaricamento. */
    static String state(Context c) {
        return flow(c).stateJson(System.currentTimeMillis(), Lang.get(c), Installer.json());
    }
}
