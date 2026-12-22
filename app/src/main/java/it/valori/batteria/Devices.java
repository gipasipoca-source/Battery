package it.valori.batteria;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Batteria dei dispositivi Bluetooth collegati (orologio, cuffie...). Android la tiene in
 * BluetoothDevice.getBatteryLevel(), un metodo nascosto: si legge via reflection e, se il
 * telefono non lo permette o il dispositivo non la comunica, semplicemente non compare.
 *
 * Per non dipendere dall'app aperta: ogni valore letto o ricevuto viene ricordato (anche a app
 * chiusa, con gli avvisi Bluetooth) e, se il sistema risponde "sconosciuto" mentre il dispositivo è
 * ancora collegato, si usa l'ultimo valore noto.
 */
final class Devices {
    static final int WATCH = 0, AUDIO = 1, OTHER = 2;
    static final String BATTERY_ACTION = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED";
    private static final String BATTERY_EXTRA = "android.bluetooth.device.extra.BATTERY_LEVEL";
    private static final String PREFS = "settings", KEY = "devices", STORE = "devices_seen";
    private static final long CACHE_MS = 20_000, SEEN_CONNECTED_MS = 6 * 3_600_000L, SEEN_UNKNOWN_MS = 30 * 60_000L;

    static final class Item {
        final String name;
        final int level, kind;

        Item(String name, int level, int kind) {
            this.name = name;
            this.level = level;
            this.kind = kind;
        }
    }

    private static volatile List<Item> cache = new ArrayList<>();
    private static volatile long cacheAt;
    private static volatile String problem = "";
    private static final AtomicBoolean refreshing = new AtomicBoolean();

    private Devices() {
    }

    static boolean enabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true);
    }

    static void setEnabled(Context context, boolean on) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply();
        invalidate();
    }

    static void invalidate() {
        cacheAt = 0;
    }

    static boolean allowed(Context context) {
        return Build.VERSION.SDK_INT < 31
                || context.checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == PackageManager.PERMISSION_GRANTED;
    }

    // ---- Valori ricordati

    private static JSONObject seen(Context context) {
        try {
            return new JSONObject(context.getSharedPreferences(STORE, Context.MODE_PRIVATE).getString("seen", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static void save(Context context, JSONObject all) {
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().putString("seen", all.toString()).apply();
    }

    private static synchronized void remember(Context context, String address, String name, int level, int kind) {
        if (address == null) return;
        try {
            JSONObject all = seen(context);
            long now = System.currentTimeMillis();
            JSONObject old = all.optJSONObject(address);
            // Niente scritture inutili: stesso valore, registrato da poco.
            if (old != null && old.optInt("l", -1) == level && name.equals(old.optString("n"))
                    && now - old.optLong("t") < 60_000) return;
            all.put(address, new JSONObject().put("n", name).put("l", level).put("k", kind).put("t", now));
            save(context, all);
        } catch (JSONException ignored) {
            // non si ricorda, pazienza
        }
    }

    private static synchronized void forget(Context context, String address) {
        if (address == null) return;
        JSONObject all = seen(context);
        if (all.has(address)) {
            all.remove(address);
            save(context, all);
        }
    }

    /** Avvisi Bluetooth: batteria cambiata (valore nuovo) o dispositivo scollegato (valore da togliere). */
    @SuppressWarnings("deprecation")
    static void onEvent(Context context, Intent intent) {
        String a = intent.getAction();
        if (a == null) return;
        invalidate();
        try {
            BluetoothDevice d;
            if (Build.VERSION.SDK_INT >= 33) {
                d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
            } else {
                d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            }
            if (d == null) return;
            if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(a)) {
                forget(context, d.getAddress());
            } else if (BATTERY_ACTION.equals(a) && allowed(context)) {
                int l = intent.getIntExtra(BATTERY_EXTRA, -1);
                if (l >= 0 && l <= 100) {
                    String name = d.getName();
                    if (name == null) name = Lang.s(context, R.string.device);
                    remember(context, d.getAddress(), name, l, kind(d, name));
                }
            }
        } catch (RuntimeException ignored) {
            // avviso incompleto: si rilegge comunque al prossimo aggiornamento
        }
    }

    /** true / false se il telefono lo dice, null se non lo sa (metodo nascosto non disponibile). */
    private static Boolean connected(BluetoothDevice d) {
        try {
            return (Boolean) BluetoothDevice.class.getMethod("isConnected").invoke(d);
        } catch (Exception e) {
            return null;
        }
    }

    // ---- Lettura

    /** Dispositivi che comunicano la batteria, al massimo tre: prima gli orologi, poi le cuffie. */
    static synchronized List<Item> read(Context context) {
        long now = SystemClock.elapsedRealtime();
        if (cacheAt != 0 && now - cacheAt < CACHE_MS) return cache;
        List<Item> out = new ArrayList<>();
        String why = "";
        try {
            if (!allowed(context)) {
                why = Lang.s(context, R.string.this_app_needs_the_nearby_devices_perm);
            } else {
                BluetoothManager m = context.getSystemService(BluetoothManager.class);
                BluetoothAdapter a = m == null ? null : m.getAdapter();
                if (a == null || !a.isEnabled()) {
                    why = Lang.s(context, R.string.bluetooth_is_off);
                } else {
                    Method level = BluetoothDevice.class.getMethod("getBatteryLevel");
                    JSONObject store = seen(context);
                    long wall = System.currentTimeMillis();
                    String error = "";
                    for (BluetoothDevice d : a.getBondedDevices()) {
                        String name = null;
                        try {
                            name = d.getName();
                        } catch (RuntimeException ignored) {
                            // nome non disponibile
                        }
                        if (name == null) name = Lang.s(context, R.string.device);
                        int kind = kind(d, name);
                        int l = -1;
                        try {
                            l = (Integer) level.invoke(d);
                        } catch (Exception e) {
                            // un dispositivo che non risponde non deve far perdere gli altri
                            Throwable c = e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;
                            error = c.getClass().getSimpleName();
                        }
                        if (l >= 0 && l <= 100) {
                            remember(context, d.getAddress(), name, l, kind);
                            out.add(new Item(name, l, kind));
                            continue;
                        }
                        // "Sconosciuto": capita subito dopo la connessione o a app chiusa.
                        // Se il dispositivo è ancora collegato vale l'ultimo valore noto.
                        JSONObject e = store.optJSONObject(d.getAddress());
                        if (e != null) {
                            long age = wall - e.optLong("t");
                            Boolean on = connected(d);
                            boolean fresh = on == null ? age < SEEN_UNKNOWN_MS : on && age < SEEN_CONNECTED_MS;
                            if (fresh) out.add(new Item(e.optString("n", name), e.optInt("l"), e.optInt("k", kind)));
                        }
                    }
                    if (out.isEmpty()) {
                        why = error.isEmpty()
                                ? Lang.s(context, R.string.no_connected_device_reports_its_batter)
                                : Lang.s(context, R.string.reading_failed) + error + ").";
                    }
                }
            }
        } catch (NoSuchMethodException e) {
            why = Lang.s(context, R.string.this_phone_does_not_allow_reading_the);
        } catch (Throwable e) {
            why = Lang.s(context, R.string.reading_failed) + e.getClass().getSimpleName() + ").";
        }
        out.sort((x, y) -> Integer.compare(x.kind, y.kind));
        problem = why;
        cache = out.size() > 3 ? new ArrayList<>(out.subList(0, 3)) : out;
        cacheAt = now;
        return cache;
    }

    /**
     * Per la scheda Stato dell'app, che si aggiorna ogni secondo: restituisce subito l'ultima lettura
     * e, se è vecchia, ne avvia una nuova in secondo piano, così l'interfaccia non aspetta il Bluetooth.
     */
    static JSONArray json(Context context) {
        if ((cacheAt == 0 || SystemClock.elapsedRealtime() - cacheAt >= CACHE_MS) && refreshing.compareAndSet(false, true)) {
            Context app = context.getApplicationContext();
            new Thread(() -> {
                try {
                    read(app);
                } finally {
                    refreshing.set(false);
                }
            }, "devices").start();
        }
        JSONArray out = new JSONArray();
        try {
            for (Item i : cache) {
                out.put(new JSONObject().put("name", i.name).put("level", i.level).put("kind", i.kind));
            }
        } catch (JSONException e) {
            return new JSONArray();
        }
        return out;
    }

    /** Perché non compare nessun dispositivo (vuoto se ne è stato trovato almeno uno). */
    static String note(Context context) {
        return cacheAt == 0 && cache.isEmpty() ? Lang.s(context, R.string.reading) : problem;
    }

    private static int kind(BluetoothDevice d, String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (n.contains("watch")) return WATCH;
        if (n.contains("buds") || n.contains("pods") || n.contains("headphone") || n.contains("cuffie")) return AUDIO;
        try {
            BluetoothClass c = d.getBluetoothClass();
            if (c != null) {
                int major = c.getMajorDeviceClass();
                if (major == BluetoothClass.Device.Major.WEARABLE) return WATCH;
                if (major == BluetoothClass.Device.Major.AUDIO_VIDEO) return AUDIO;
            }
        } catch (RuntimeException ignored) {
            // classe non disponibile
        }
        return OTHER;
    }

    /** Frase per la scheda Dettagli: cosa è stato trovato, o perché non compare niente. */
    static String describe(Context context) {
        invalidate();
        List<Item> list = read(context);
        if (list.isEmpty()) return problem;
        StringBuilder s = new StringBuilder(Lang.s(context, R.string.found));
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) s.append(", ");
            s.append(list.get(i).name).append(' ').append(list.get(i).level).append('%');
        }
        return s.toString();
    }
}
