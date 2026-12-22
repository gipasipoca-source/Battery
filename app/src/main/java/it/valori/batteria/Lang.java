package it.valori.batteria;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;

import java.util.Locale;

/**
 * Lingua dell'app. Scelta: "auto" (predefinita: italiano se il telefono è in italiano, altrimenti inglese),
 * "it" o "en". I testi sono in res/values (italiano) e res/values-en (inglese).
 */
final class Lang {
    private static final String PREFS = "settings", KEY = "lang";

    private Lang() {
    }

    /** La scelta salvata: "auto", "it" o "en". */
    static String pref(Context context) {
        String l = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "auto");
        return "it".equals(l) || "en".equals(l) ? l : "auto";
    }

    static void set(Context context, String choice) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, choice).apply();
    }

    /** La lingua in uso: "it" o "en". */
    static String get(Context context) {
        String p = pref(context);
        if (!"auto".equals(p)) return p;
        Locale system = Resources.getSystem().getConfiguration().getLocales().get(0);
        return "it".equals(system.getLanguage()) ? "it" : "en";
    }

    static boolean it(Context context) {
        return "it".equals(get(context));
    }

    /** Un contesto con la lingua in uso: serve perché la scelta può essere diversa da quella del telefono. */
    static Context ctx(Context context) {
        Configuration cfg = new Configuration(context.getResources().getConfiguration());
        cfg.setLocale(new Locale(get(context)));
        return context.createConfigurationContext(cfg);
    }

    /** Un testo dalle risorse, nella lingua in uso. */
    static String s(Context context, int id) {
        return ctx(context).getString(id);
    }

    /** Formato dei numeri: it-IT o en-US. */
    static Locale locale(Context context) {
        return it(context) ? Locale.ITALY : Locale.US;
    }
}
