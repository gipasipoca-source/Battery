package it.valori.batteria;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

/**
 * Tiene il widget aggiornato in tempo reale: Android non permette di ricevere le variazioni
 * della batteria da un'app chiusa, quindi serve un servizio in primo piano con una notifica silenziosa.
 */
public class LiveService extends Service {
    private static final String CHANNEL = "live", PREFS = "settings", KEY = "live";
    private static final int ID = 1;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable recheck = () -> {
        Devices.invalidate();
        refresh(false);
    };
    private long lastUpdate;
    private int lastLevel = -1, lastStatus = -1, lastPlug = -1, lastTemp = Integer.MIN_VALUE;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String a = intent.getAction();
            if (Intent.ACTION_BATTERY_CHANGED.equals(a)) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                int plug = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
                int temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
                boolean state = level != lastLevel || status != lastStatus || plug != lastPlug;
                boolean tempChanged = temp != lastTemp;
                lastLevel = level;
                lastStatus = status;
                lastPlug = plug;
                lastTemp = temp;
                long now = SystemClock.elapsedRealtime();
                // Livello e caricatore subito; il resto al massimo ogni 15 secondi, e solo a schermo acceso.
                if (state || (tempChanged || now - lastUpdate > 15_000) && now - lastUpdate > 5_000 && interactive()) {
                    refresh(state);
                }
            } else if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                return;
            } else {
                if (a != null && a.startsWith("android.bluetooth.")) {
                    Devices.onEvent(context, intent);
                    if (android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED.equals(a)) {
                        // Dopo la connessione la batteria arriva con qualche secondo di ritardo.
                        handler.removeCallbacks(recheck);
                        handler.postDelayed(recheck, 8_000);
                        handler.postDelayed(recheck, 40_000);
                    }
                }
                // Schermo acceso, sblocco o cambio di tema: si ridisegna subito.
                refresh(false);
            }
        }
    };

    private boolean interactive() {
        return getSystemService(PowerManager.class).isInteractive();
    }

    private void refresh(boolean notify) {
        lastUpdate = SystemClock.elapsedRealtime();
        BatteryWidget.updateAll(this);
        if (notify) getSystemService(NotificationManager.class).notify(ID, notification());
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, Lang.s(this, R.string.widget_updates),
                NotificationManager.IMPORTANCE_MIN);
        channel.setShowBadge(false);
        nm.createNotificationChannel(channel);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
        // Batteria di orologio, cuffie e altri dispositivi collegati.
        f.addAction(Devices.BATTERY_ACTION);
        f.addAction(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver, f);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = notification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(ID, n);
        }
        refresh(false);
        return START_STICKY;
    }

    private Notification notification() {
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        String text = Lang.s(this, R.string.widget_updating_in_real_time);
        if (b != null) {
            int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int level = scale > 0 ? b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale : 0;
            int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            text = level + "% · " + (status == BatteryManager.BATTERY_STATUS_CHARGING ? Lang.s(this, R.string.charging_3)
                    : status == BatteryManager.BATTERY_STATUS_FULL ? Lang.s(this, R.string.fully_charged_2)
                    : b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) > 0 ? Lang.s(this, R.string.plugged_in)
                    : Lang.s(this, R.string.discharging_2));
        }
        PendingIntent open = PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_battery)
                .setContentTitle(Lang.s(this, R.string.battery))
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .build();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(recheck);
        try {
            unregisterReceiver(receiver);
        } catch (RuntimeException ignored) {
            // già tolto
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---- Avvio e arresto

    static boolean enabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true);
    }

    static void setEnabled(Context context, boolean on) {
        SharedPreferences.Editor e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        e.putBoolean(KEY, on).apply();
        sync(context);
    }

    /** Accende il servizio se c'è un widget e l'opzione è attiva, altrimenti lo spegne. */
    static void sync(Context context) {
        Context app = context.getApplicationContext();
        Intent i = new Intent(app, LiveService.class);
        if (enabled(app) && BatteryWidget.hasWidgets(app)) {
            try {
                app.startForegroundService(i);
            } catch (RuntimeException e) {
                // Android non lo permette quando l'app è in secondo piano: riprova all'apertura.
            }
        } else {
            app.stopService(i);
        }
    }
}
