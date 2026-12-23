package it.valori.batteria;

import android.content.Context;
import android.content.res.Configuration;

/**
 * Tema scelto dall'utente: "auto" (segue Android), "light", "dark", "amoled" (nero puro) o "dynamic" (colori di Android 12+, solo nell'app).
 * Il widget con "dynamic" si comporta come "auto": segue il chiaro o scuro di Android.
 */
final class Theme {
    static final int BG_LIGHT = 0xFFF2F2F4, BG_DARK = 0xFF000000;
    private static final String PREFS = "settings", KEY = "theme";

    private Theme() {
    }

    static String get(Context context) {
        String t = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "auto");
        return "light".equals(t) || "dark".equals(t) || "amoled".equals(t) || "dynamic".equals(t) ? t : "auto";
    }

    static boolean valid(String theme) {
        return "auto".equals(theme) || "light".equals(theme) || "dark".equals(theme) || "amoled".equals(theme)
                || "dynamic".equals(theme);
    }

    /** Vero se il tema è fisso (chiaro, scuro, Amoled); in automatico e in dinamico i colori seguono Android. */
    static boolean manual(Context context) {
        String t = get(context);
        return "light".equals(t) || "dark".equals(t) || "amoled".equals(t);
    }

    static boolean dynamic(Context context) {
        return "dynamic".equals(get(context));
    }

    /** Vero se Android è in modalità scura. */
    static boolean systemNight(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    static void set(Context context, String theme) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, theme).apply();
    }

    static boolean amoled(Context context) {
        return "amoled".equals(get(context));
    }

    /** Vero se ora va usato il tema scuro. */
    static boolean night(Context context) {
        switch (get(context)) {
            case "dark":
            case "amoled":
                return true;
            case "light":
                return false;
            default:
                return systemNight(context);
        }
    }
}
