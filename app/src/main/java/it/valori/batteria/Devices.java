package it.valori.batteria;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Batteria dei dispositivi Bluetooth collegati (orologio, cuffie...). Android la tiene in
 * BluetoothDevice.getBatteryLevel(), un metodo nascosto: si legge via reflection e, se il
 * telefono non lo permette o il dispositivo non la comunica, semplicemente non compare.
 */
final class Devices {
    static final int WATCH = 0, AUDIO = 1, OTHER = 2;
    private static final String PREFS = "settings", KEY = "devices";
    private static final long CACHE_MS = 20_000;

    static final class Item {
        final String name;
        final int level, kind;

        Item(String name, int level, int kind) {
            this.name = name;
            this.level = level;
            this.kind = kind;
        }
    }

    private static List<Item> cache = new ArrayList<>();
    private static long cacheAt;
    private static String problem = "";

    private Devices() {
    }

    static boolean enabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true);
    }

    static void setEnabled(Context context, boolean on) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply();
        invalidate();
    }

    static synchronized void invalidate() {
        cacheAt = 0;
    }

    static boolean allowed(Context context) {
        return Build.VERSION.SDK_INT < 31
                || context.checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == PackageManager.PERMISSION_GRANTED;
    }

    /** Dispositivi che comunicano la batteria, al massimo tre: prima gli orologi, poi le cuffie. */
    static synchronized List<Item> read(Context context) {
        long now = SystemClock.elapsedRealtime();
        if (cacheAt != 0 && now - cacheAt < CACHE_MS) return cache;
        List<Item> out = new ArrayList<>();
        problem = "";
        try {
            if (!allowed(context)) {
                problem = "Serve il permesso «Dispositivi nelle vicinanze» per questa app.";
            } else {
                BluetoothManager m = context.getSystemService(BluetoothManager.class);
                BluetoothAdapter a = m == null ? null : m.getAdapter();
                if (a == null || !a.isEnabled()) {
                    problem = "Il Bluetooth è spento.";
                } else {
                    Method level = BluetoothDevice.class.getMethod("getBatteryLevel");
                    for (BluetoothDevice d : a.getBondedDevices()) {
                        int l = (Integer) level.invoke(d);
                        if (l < 0 || l > 100) continue;
                        String name = d.getName();
                        out.add(new Item(name == null ? "Dispositivo" : name, l, kind(d, name)));
                    }
                    if (out.isEmpty()) problem = "Nessun dispositivo collegato comunica la batteria.";
                }
            }
        } catch (NoSuchMethodException e) {
            problem = "Questo telefono non permette di leggere la batteria dei dispositivi.";
        } catch (Throwable e) {
            problem = "Lettura non riuscita.";
        }
        out.sort((x, y) -> Integer.compare(x.kind, y.kind));
        cache = out.size() > 3 ? new ArrayList<>(out.subList(0, 3)) : out;
        cacheAt = now;
        return cache;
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
        StringBuilder s = new StringBuilder("Trovati: ");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) s.append(", ");
            s.append(list.get(i).name).append(' ').append(list.get(i).level).append('%');
        }
        return s.toString();
    }
}
