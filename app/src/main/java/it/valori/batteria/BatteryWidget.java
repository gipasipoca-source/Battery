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
import android.graphics.Color;
import android.os.BatteryManager;
import android.os.Build;
import android.os.SystemClock;
import android.widget.RemoteViews;

import java.util.Locale;

/** Widget 4×2. Lo sfondo semitrasparente viene sfocato da One UI Home. */
public class BatteryWidget extends AppWidgetProvider {
    private static final String REFRESH = "it.valori.batteria.WIDGET_REFRESH";
    static final String PREFS = "widget";
    static final int DEFAULT_OPACITY = 55;

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (REFRESH.equals(intent.getAction())) updateAll(context);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        updateAll(context);
        schedule(context);
    }

    @Override
    public void onDisabled(Context context) {
        context.getSystemService(AlarmManager.class).cancel(refresh(context));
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

    static void updateAll(Context context) {
        int[] ids = ids(context);
        if (ids.length == 0) return;
        AppWidgetManager.getInstance(context).updateAppWidget(ids, views(context));
    }

    private static RemoteViews views(Context context) {
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_battery);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int limit = prefs.getInt("limit", -1);
        int cycles = prefs.getInt("cycles", -1);
        int health = prefs.getInt("health", -1);

        Intent b = context.getApplicationContext()
                .registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) {
            int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int level = scale > 0 ? b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale : 0;
            int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) > 0;

            String state;
            if (status == BatteryManager.BATTERY_STATUS_FULL) {
                state = "Carica completa";
            } else if (status == BatteryManager.BATTERY_STATUS_CHARGING) {
                long eta = context.getSystemService(BatteryManager.class).computeChargeTimeRemaining();
                state = eta > 0 ? "In carica\n" + duration(eta) + " rimanenti" : "In carica";
            } else if (plugged && limit > 0 && limit < 100 && level >= limit) {
                state = "Fermo al limite";
            } else {
                state = plugged ? "Non in carica" : "In scarica";
            }

            v.setTextViewText(R.id.w_level, level + "%");
            v.setTextViewText(R.id.w_state, state);
            v.setProgressBar(R.id.w_bar, 100, level, false);
            v.setTextViewText(R.id.w_temp, String.format(Locale.ITALY, "%.1f°",
                    b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f));
        }
        v.setTextViewText(R.id.w_limit, limit <= 0 ? "–" : limit == 100 ? "No" : limit + "%");
        v.setTextViewText(R.id.w_cycles, cycles > 0 ? String.valueOf(cycles) : "–");
        v.setTextViewText(R.id.w_health, health > 0 ? health + "%" : "–");

        // Opacità 0–100 → alfa 1–254: fuori da questo intervallo One UI non sfoca.
        int alpha = 1 + Math.round(prefs.getInt("opacity", DEFAULT_OPACITY) * 253 / 100f);
        int light = Color.argb(alpha, 255, 255, 255);
        int dark = Color.argb(alpha, 23, 23, 26);
        if (Build.VERSION.SDK_INT >= 31) {
            v.setColorInt(android.R.id.background, "setBackgroundColor", light, dark);
        } else {
            boolean night = (context.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            v.setInt(android.R.id.background, "setBackgroundColor", night ? dark : light);
        }

        v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(context, 1,
                new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.w_settings, PendingIntent.getActivity(context, 2,
                new Intent(context, WidgetSettingsActivity.class), PendingIntent.FLAG_IMMUTABLE));
        return v;
    }

    private static String duration(long ms) {
        long m = Math.round(ms / 60000.0);
        return m >= 60 ? (m / 60) + " h " + (m % 60) + " min" : m + " min";
    }
}
