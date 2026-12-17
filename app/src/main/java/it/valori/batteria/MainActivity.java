package it.valori.batteria;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

/** Legge i valori della batteria ogni secondo e li passa alla schermata HTML. */
public class MainActivity extends Activity implements Runnable {
    private WebView web;

    // Shizuku è facoltativo: serve per i dati che Android non passa alle app.
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Shizuku.UserServiceArgs serviceArgs;
    private volatile IBatteryService service;
    private volatile String dump;
    private boolean binding, asked;
    private volatile long lastRead;
    private volatile String limitError = "";
    private volatile int writes;
    private double design;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (binder != null && binder.pingBinder()) {
                service = IBatteryService.Stub.asInterface(binder);
            }
            binding = false;
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            binding = false;
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        serviceArgs = new Shizuku.UserServiceArgs(
                new ComponentName(getPackageName(), BatteryService.class.getName()))
                .daemon(false)
                .processNameSuffix("shizuku")
                .version(BuildConfig.VERSION_CODE);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.setBackgroundColor(getColor(R.color.bg));
        design = designCapacity();
        // La pagina è solo quella inclusa nell'app: l'unica funzione esposta è il limite di carica.
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void setLimit(int percent) {
                final IBatteryService s = service;
                if (s == null || percent < 50 || percent > 100) return;
                worker.execute(() -> {
                    try {
                        limitError = s.setChargeLimit(percent);
                        if (limitError.isEmpty()) {
                            getPreferences(MODE_PRIVATE).edit().putInt("limit", percent).apply();
                        }
                    } catch (Exception e) {
                        limitError = "Errore: " + e.getMessage();
                    }
                    writes++;
                    lastRead = 0;
                });
            }

            /** Ultimi valori letti con Shizuku, da mostrare nel widget. -1 = non disponibile. */
            @JavascriptInterface
            public void cache(int cycles, int health, int limit) {
                getSharedPreferences(BatteryWidget.PREFS, MODE_PRIVATE).edit()
                        .putInt("cycles", cycles).putInt("health", health).putInt("limit", limit).apply();
                BatteryWidget.updateAll(MainActivity.this);
            }
        }, "app");
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.post(this);
    }

    @Override
    protected void onPause() {
        web.removeCallbacks(this);
        BatteryWidget.updateAll(this);
        BatteryWidget.schedule(this);
        super.onPause();
    }

    /** Capacità di progetto in mAh (API interna di Android); 0 se non leggibile. */
    private double designCapacity() {
        try {
            Class<?> profile = Class.forName("com.android.internal.os.PowerProfile");
            Object p = profile.getConstructor(android.content.Context.class).newInstance(this);
            return (Double) profile.getMethod("getBatteryCapacity").invoke(p);
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    protected void onDestroy() {
        try {
            if (Shizuku.pingBinder()) Shizuku.unbindUserService(serviceArgs, connection, true);
        } catch (RuntimeException ignored) {
            // Shizuku si è fermato nel frattempo
        }
        worker.shutdown();
        super.onDestroy();
    }

    /** Stato di Shizuku; chiede il permesso, collega il servizio e legge ogni 5 secondi. */
    private String shizuku() {
        try {
            if (!Shizuku.pingBinder()) {
                service = null;
                binding = false;
                return "off";
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                if (!asked) {
                    asked = true;
                    Shizuku.requestPermission(1);
                }
                return "perm";
            }
            final IBatteryService s = service;
            if (s == null) {
                if (!binding) {
                    binding = true;
                    Shizuku.bindUserService(serviceArgs, connection);
                }
                return "wait";
            }
            long now = SystemClock.elapsedRealtime();
            if (now - lastRead >= 5000) {
                lastRead = now;
                worker.execute(() -> {
                    try {
                        dump = s.readBattery();
                    } catch (Exception e) {
                        service = null;
                    }
                });
            }
            return "ok";
        } catch (RuntimeException e) {
            return "Errore: " + e.getMessage();
        }
    }

    @Override
    public void run() {
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        BatteryManager bm = getSystemService(BatteryManager.class);
        PowerManager pm = getSystemService(PowerManager.class);
        if (i != null) {
            try {
                JSONObject d = new JSONObject();
                d.put("level", i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1));
                d.put("scale", i.getIntExtra(BatteryManager.EXTRA_SCALE, -1));
                d.put("status", i.getIntExtra(BatteryManager.EXTRA_STATUS, -1));
                d.put("health", i.getIntExtra(BatteryManager.EXTRA_HEALTH, -1));
                d.put("plugged", i.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1));
                d.put("temp", i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1));
                d.put("voltage", i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1));
                d.put("tech", i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY));
                // Disponibili da Android 14
                d.put("cycles", i.getIntExtra("android.os.extra.CYCLE_COUNT", -1));
                d.put("mode", i.getIntExtra("android.os.extra.CHARGING_STATUS", -1));
                // Extra non documentati: non tutti i telefoni li forniscono
                d.put("maxi", i.getIntExtra("max_charging_current", -1));
                d.put("maxv", i.getIntExtra("max_charging_voltage", -1));

                d.put("charge", bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER));
                d.put("inow", bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW));
                d.put("iavg", bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE));
                d.put("pct", bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY));
                d.put("eta", bm.computeChargeTimeRemaining());

                d.put("thermal", pm.getCurrentThermalStatus());
                d.put("saver", pm.isPowerSaveMode());

                d.put("design", design);
                d.put("samsung", "samsung".equalsIgnoreCase(Build.MANUFACTURER));
                d.put("limitError", limitError);
                d.put("applied", getPreferences(MODE_PRIVATE).getInt("limit", -1));
                d.put("writes", writes);
                // Segnale privato di Samsung: caricatore rapido riconosciuto
                Bundle extras = i.getExtras();
                d.put("hv", extras != null && "true".equals(String.valueOf(extras.get("hv_charger"))));
                String shizukuState = shizuku();
                d.put("shizuku", shizukuState);
                d.put("dump", "ok".equals(shizukuState) ? dump : null);

                web.evaluateJavascript("window.update && update(" + d + ")", null);
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }
        web.postDelayed(this, 1000);
    }
}
