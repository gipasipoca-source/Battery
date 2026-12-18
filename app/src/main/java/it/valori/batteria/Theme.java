package it.valori.batteria;

import android.content.Context;
import android.content.res.Configuration;

/** Tema scelto dall'utente: "auto" (segue Android), "light", "dark" o "amoled" (nero puro). Vale per app e widget. */
final class Theme {
    static final int BG_LIGHT = 0xFFF2F2F4, BG_DARK = 0xFF000000;
    private static final String PREFS = "settings", KEY = "theme";

    private Theme() {
    }

    static String get(Context context) {
        String t = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "auto");
        return "light".equals(t) || "dark".equals(t) || "amoled".equals(t) ? t : "auto";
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
                return (context.getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        }
    }
}
