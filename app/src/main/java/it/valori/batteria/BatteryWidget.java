package it.valori.batteria;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.BatteryManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.SizeF;
import android.util.TypedValue;
import android.widget.RemoteViews;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Widget ridimensionabile a qualsiasi misura: da Android 12 il telefono sceglie da solo la
 * disposizione adatta alla dimensione. Lo sfondo semitrasparente viene sfocato da One UI Home.
 */
public class BatteryWidget extends AppWidgetProvider {
    private static final String REFRESH = "it.valori.batteria.WIDGET_REFRESH";
    static final String PREFS = "widget";
    static final int DEFAULT_OPACITY = 30;

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String a = intent.getAction();
        if (REFRESH.equals(a)) {
            // Rilegge anche i dispositivi Bluetooth: il valore in memoria potrebbe essere vecchio.
            Devices.invalidate();
            updateAll(context);
        } else if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            // Dopo un riavvio o un aggiornamento gli allarmi e il servizio vanno riavviati.
            schedule(context);
            LiveService.sync(context);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        updateAll(context);
        schedule(context);
        LiveService.sync(context);
    }

    @Override
    public void onDisabled(Context context) {
        context.getSystemService(AlarmManager.class).cancel(refresh(context));
        LiveService.sync(context);
    }

    static boolean hasWidgets(Context context) {
        return ids(context).length > 0;
    }

    private static PendingIntent refresh(Context context) {
        Intent i = new Intent(context, BatteryWidget.class).setAction(REFRESH);
        return PendingIntent.getBroadcast(context, 0, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static int[] ids(Context context) {
        return AppWidgetManager.getInstance(context)
                .getAppWidgetIds(new ComponentName(context, BatteryWidget.class));
    }

    /** Circa una volta al minuto, senza svegliare il telefono. */
    static void schedule(Context context) {
        if (ids(context).length == 0) return;
        context.getSystemService(AlarmManager.class).setInexactRepeating(AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + 60_000, 60_000, refresh(context));
    }

    /** Un aggiornamento singolo tra qualche secondo (il numero distingue più richieste insieme). */
    static void soon(Context context, long delayMs, int code) {
        Intent i = new Intent(context, BatteryWidget.class).setAction(REFRESH);
        PendingIntent p = PendingIntent.getBroadcast(context, code, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        context.getSystemService(AlarmManager.class).set(AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + delayMs, p);
    }

    static void updateAll(Context context) {
        int[] ids = ids(context);
        if (ids.length == 0) return;
        AppWidgetManager.getInstance(context).updateAppWidget(ids, views(context));
    }

    /** I valori da mostrare, uguali per tutte le disposizioni. */
    private static final class Info {
        int level, alpha;
        boolean night, charging, manual, amoled;
        /** Opacità dello sfondo a 0%: testi e icone bianchi (vedi WidgetInk). */
        boolean white;
        float tempC = Float.NaN;
        String state = "", line = "";
        String temp = "–", limit = "–", cycles = "–", health = "–";
    }

    private static Info info(Context context) {
        Info i = new Info();
        i.state = i.line = Lang.s(context, R.string.battery);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int limit = prefs.getInt("limit", -1);
        int cycles = prefs.getInt("cycles", -1);
        int health = prefs.getInt("health", -1);

        Intent b = context.getApplicationContext()
                .registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) {
            int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            i.level = scale > 0 ? b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale : 0;
            int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) > 0;
            i.charging = status == BatteryManager.BATTERY_STATUS_CHARGING;
            if (status == BatteryManager.BATTERY_STATUS_FULL) {
                i.state = Lang.s(context, R.string.fully_charged);
            } else if (status == BatteryManager.BATTERY_STATUS_CHARGING) {
                long eta = context.getSystemService(BatteryManager.class).computeChargeTimeRemaining();
                i.state = eta > 0 ? Lang.s(context, R.string.charging) + duration(eta)
                        + Lang.s(context, R.string.left) : Lang.s(context, R.string.charging_2);
            } else if (plugged && limit > 0 && limit < 100 && i.level >= limit) {
                i.state = Lang.s(context, R.string.held_at_limit);
            } else {
                i.state = plugged ? Lang.s(context, R.string.not_charging) : Lang.s(context, R.string.discharging);
            }
            i.line = i.state.replace("\n", " · ");
            i.tempC = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            i.temp = String.format(Lang.locale(context), "%.1f°", i.tempC);
        }
        i.limit = limit <= 0 ? "–" : limit == 100 ? Lang.s(context, R.string.off) : limit + "%";
        i.cycles = cycles > 0 ? String.valueOf(cycles) : "–";
        i.health = health > 0 ? health + "%" : "–";

        // Opacità 0–100 → alfa 1–254 (One UI sfoca solo in questo intervallo); a 0% lo sfondo sparisce del tutto.
        int opacity = prefs.getInt("opacity", DEFAULT_OPACITY);
        i.alpha = opacity <= 0 ? 0 : 1 + Math.round(opacity * 253 / 100f);
        i.white = WidgetInk.white(opacity);
        // Tema scelto nell'app; "automatico" e "dinamico" seguono Android.
        i.manual = Theme.manual(context);
        i.night = Theme.night(context);
        i.amoled = Theme.amoled(context);
        return i;
    }

    private static RemoteViews views(Context context) {
        Info i = info(context);
        if (Build.VERSION.SDK_INT >= 31) {
            // Misure in dp: il telefono usa la disposizione più grande che ci sta.
            Map<SizeF, RemoteViews> map = new LinkedHashMap<>();
            // Piccolo: un arco (batteria); da 2 celle in su due archi (batteria e temperatura).
            map.put(new SizeF(40, 40), mini(context, i, false));
            map.put(new SizeF(110, 40), mini(context, i, true));
            map.put(new SizeF(200, 40), strip(context, i));
            map.put(new SizeF(100, 150), square(context, i, false));
            map.put(new SizeF(100, 210), square(context, i, true));
            map.put(new SizeF(200, 112), full(context, i, false));
            map.put(new SizeF(200, 230), full(context, i, true));
            return new RemoteViews(map);
        }
        return full(context, i, false);
    }

    /** Sfondo con velo semitrasparente (One UI Home lo sfoca) e tocchi, uguali in ogni disposizione. */
    private static RemoteViews base(Context context, Info i, int layout) {
        RemoteViews v = new RemoteViews(context.getPackageName(), layout);
        int light = Color.argb(i.alpha, 255, 255, 255);
        // Come i widget Samsung: One UI Home sfoca lo sfondo e sopra mette un velo bianco (tema chiaro)
        // o nero (tema scuro); qui si sceglie solo quanto è fitto, con il cursore dell'opacità.
        int dark = Color.argb(i.alpha, 0, 0, 0);
        if (Build.VERSION.SDK_INT >= 31 && !i.manual) {
            // Automatico: lo sfondo cambia da solo con il tema di Android.
            v.setColorInt(android.R.id.background, "setBackgroundColor", light, dark);
        } else {
            v.setInt(android.R.id.background, "setBackgroundColor", i.night ? dark : light);
        }
        v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(context, 1,
                new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        return v;
    }

    /**
     * Con il tema scelto a mano i colori dei testi si impostano qui; in automatico lo fanno le risorse.
     * Con l'opacità dello sfondo a 0% i testi sono sempre bianchi (principali #FFFFFF, secondari alfa 0,85), in ogni tema.
     */
    private static void ink(RemoteViews v, Info i, int[] text, int[] muted, boolean bar) {
        int t = WidgetInk.text(i.white, i.manual, i.night), m = WidgetInk.muted(i.white, i.manual, i.night);
        if (t != 0) for (int id : text) v.setTextColor(id, t);
        if (m != 0) for (int id : muted) v.setTextColor(id, m);
        if (i.manual && bar && Build.VERSION.SDK_INT >= 31) {
            v.setColorStateList(R.id.w_bar, "setProgressTintList",
                    android.content.res.ColorStateList.valueOf(i.night ? 0xFF3DDC84 : 0xFF179A58));
        }
    }

    private static final int[] STATS = {R.id.w_temp, R.id.w_limit, R.id.w_cycles, R.id.w_health};
    private static final int[] LABELS = {R.id.w_k_temp, R.id.w_k_limit, R.id.w_k_cycles, R.id.w_k_health};

    /** Le scritte sotto i valori, nella lingua scelta. */
    private static void labels(Context context, RemoteViews v) {
        v.setTextViewText(R.id.w_k_temp, Lang.s(context, R.string.temp));
        v.setTextViewText(R.id.w_k_limit, Lang.s(context, R.string.limit));
        v.setTextViewText(R.id.w_k_cycles, Lang.s(context, R.string.cycles));
        v.setTextViewText(R.id.w_k_health, Lang.s(context, R.string.health));
    }

    private static RemoteViews mini(Context context, Info i, boolean dual) {
        RemoteViews v = base(context, i, R.layout.widget_battery_mini);
        Bitmap art = Gauges.render(i.level, i.charging, i.tempC, i.night, dual, i.white);
        v.setImageViewBitmap(R.id.w_gauge, art);
        v.setContentDescription(R.id.w_gauge, Lang.s(context, R.string.battery_2) + i.level + "%"
                + (dual && !Float.isNaN(i.tempC) ? Lang.s(context, R.string.temperature) + Math.round(i.tempC)
                + Lang.s(context, R.string.degrees) : ""));
        return v;
    }

    private static RemoteViews strip(Context context, Info i) {
        RemoteViews v = base(context, i, R.layout.widget_battery_strip);
        v.setTextViewText(R.id.w_level, i.level + "%");
        v.setTextViewText(R.id.w_state, i.line);
        v.setProgressBar(R.id.w_bar, 100, i.level, false);
        ink(v, i, new int[]{R.id.w_level}, new int[]{R.id.w_state}, true);
        return v;
    }

    private static RemoteViews square(Context context, Info i, boolean tall) {
        RemoteViews v = base(context, i, R.layout.widget_battery_square);
        v.setTextViewText(R.id.w_level, i.level + "%");
        v.setTextViewText(R.id.w_state, i.state);
        v.setProgressBar(R.id.w_bar, 100, i.level, false);
        v.setTextViewText(R.id.w_temp, i.temp);
        v.setTextViewText(R.id.w_limit, i.limit);
        v.setTextViewText(R.id.w_cycles, i.cycles);
        v.setTextViewText(R.id.w_health, i.health);
        labels(context, v);
        if (tall) v.setViewVisibility(R.id.w_row2, android.view.View.VISIBLE);
        ink(v, i, concat(new int[]{R.id.w_level}, STATS), concat(new int[]{R.id.w_state}, LABELS), true);
        return v;
    }

    private static RemoteViews full(Context context, Info i, boolean big) {
        RemoteViews v = base(context, i, R.layout.widget_battery);
        v.setTextViewText(R.id.w_level, i.level + "%");
        v.setTextViewText(R.id.w_state, i.state);
        v.setProgressBar(R.id.w_bar, 100, i.level, false);
        v.setTextViewText(R.id.w_temp, i.temp);
        v.setTextViewText(R.id.w_limit, i.limit);
        v.setTextViewText(R.id.w_cycles, i.cycles);
        v.setTextViewText(R.id.w_health, i.health);
        labels(context, v);
        devices(context, v, i, big);
        ink(v, i, concat(new int[]{R.id.w_level, R.id.w_d1_t, R.id.w_d2_t, R.id.w_d3_t}, STATS),
                concat(new int[]{R.id.w_state}, LABELS), true);
        if (big) {
            // Widget grande: testi e barra più grandi.
            v.setTextViewTextSize(R.id.w_level, TypedValue.COMPLEX_UNIT_SP, 56);
            v.setTextViewTextSize(R.id.w_state, TypedValue.COMPLEX_UNIT_SP, 16);
            for (int id : new int[]{R.id.w_temp, R.id.w_limit, R.id.w_cycles, R.id.w_health}) {
                v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, 22);
            }
            for (int id : new int[]{R.id.w_k_temp, R.id.w_k_limit, R.id.w_k_cycles, R.id.w_k_health}) {
                v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, 13);
            }
            v.setViewLayoutHeight(R.id.w_bar, 16, TypedValue.COMPLEX_UNIT_DIP);
        }
        return v;
    }

    /** Batterie dei dispositivi Bluetooth collegati, in alto a destra del widget completo. */
    private static void devices(Context context, RemoteViews v, Info i, boolean big) {
        java.util.List<Devices.Item> list = Devices.enabled(context)
                ? Devices.read(context) : new java.util.ArrayList<>();
        v.setViewVisibility(R.id.w_devs, list.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        int[][] rows = {{R.id.w_d1, R.id.w_d1_i, R.id.w_d1_t}, {R.id.w_d2, R.id.w_d2_i, R.id.w_d2_t},
                {R.id.w_d3, R.id.w_d3_i, R.id.w_d3_t}};
        int light = 0xFF4E4E57, dark = 0xFFC2C2CB;
        for (int k = 0; k < rows.length; k++) {
            if (k >= list.size()) {
                v.setViewVisibility(rows[k][0], android.view.View.GONE);
                continue;
            }
            Devices.Item d = list.get(k);
            v.setViewVisibility(rows[k][0], android.view.View.VISIBLE);
            v.setImageViewResource(rows[k][1], d.kind == Devices.WATCH ? R.drawable.ic_dev_watch
                    : d.kind == Devices.AUDIO ? R.drawable.ic_dev_audio : R.drawable.ic_dev_bt);
            v.setTextViewText(rows[k][2], d.level + "%");
            // L'icona prende il colore dei testi secondari, anche con il tema scelto a mano; con l'opacità a 0% è bianca.
            if (i.white) {
                v.setInt(rows[k][1], "setColorFilter", WidgetInk.icon(true));
            } else if (Build.VERSION.SDK_INT >= 31 && !i.manual) {
                v.setColorInt(rows[k][1], "setColorFilter", light, dark);
            } else {
                v.setInt(rows[k][1], "setColorFilter", i.night ? dark : light);
            }
            if (big) {
                v.setTextViewTextSize(rows[k][2], TypedValue.COMPLEX_UNIT_SP, 15);
                if (Build.VERSION.SDK_INT >= 31) {
                    v.setViewLayoutWidth(rows[k][1], 16, TypedValue.COMPLEX_UNIT_DIP);
                    v.setViewLayoutHeight(rows[k][1], 16, TypedValue.COMPLEX_UNIT_DIP);
                }
            }
        }
    }

    private static int[] concat(int[] a, int[] b) {
        int[] out = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static String duration(long ms) {
        long m = Math.round(ms / 60000.0);
        return m >= 60 ? (m / 60) + " h " + (m % 60) + " min" : m + " min";
    }
}
