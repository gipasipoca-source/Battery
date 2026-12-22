package it.valori.batteria;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.display.DisplayManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Size;
import android.util.SizeF;
import android.view.Display;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Informazioni sul telefono: processore, memoria, schermo, fotocamere, sensori. */
final class DeviceInfo {
    private static JSONArray cameras, sensors;
    private static String cachedLang;

    private DeviceInfo() {
    }

    private static final class Section {
        final JSONObject json = new JSONObject();
        final JSONArray rows = new JSONArray();

        Section(String title) throws JSONException {
            json.put("t", title).put("r", rows);
        }

        void add(String label, String value) {
            if (value == null || value.isEmpty()) return;
            rows.put(new JSONArray().put(label).put(value));
        }
    }

    static JSONObject collect(Context context) throws JSONException {
        // Fotocamere e sensori si ricordano già tradotti: se cambia la lingua si rileggono.
        String lang = Lang.get(context);
        if (!lang.equals(cachedLang)) {
            cameras = null;
            sensors = null;
            cachedLang = lang;
        }
        JSONArray all = new JSONArray();
        all.put(device(context).json);
        all.put(processor(context).json);
        all.put(memory(context).json);
        all.put(display(context).json);
        Section cam = new Section(Lang.s(context, R.string.cameras));
        for (String[] r : cameras(context)) cam.add(r[0], r[1]);
        all.put(cam.json);
        all.put(features(context).json);
        return new JSONObject().put("sections", all);
    }

    // ---- Dispositivo

    private static Section device(Context context) throws JSONException {
        Section s = new Section(Lang.s(context, R.string.device));
        s.add(Lang.s(context, R.string.model), capital(Build.MANUFACTURER) + " " + Build.MODEL);
        try {
            s.add(Lang.s(context, R.string.phone_name), Settings.Global.getString(context.getContentResolver(), "device_name"));
        } catch (RuntimeException ignored) {
            // impostazione non leggibile
        }
        s.add(Lang.s(context, R.string.product_code), Build.DEVICE);
        s.add("Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        String oneUi = oneUi();
        if (oneUi != null) s.add("One UI", oneUi);
        s.add(Lang.s(context, R.string.security_patch), Build.VERSION.SECURITY_PATCH);
        s.add("Kernel", System.getProperty("os.version"));
        s.add(Lang.s(context, R.string.uptime), duration(context, SystemClock.elapsedRealtime()));
        return s;
    }

    /** One UI dal numero interno di Samsung: 150100 = 6.1, 170000 = 8.0, 180000 = 9.0. */
    private static String oneUi() {
        try {
            int sem = Build.VERSION.class.getField("SEM_PLATFORM_INT").getInt(null);
            if (sem < 100000) return null;
            return (sem / 10000 - 9) + "." + (sem % 10000) / 100;
        } catch (Exception e) {
            return null;
        }
    }

    // ---- Processore

    private static Section processor(Context context) throws JSONException {
        Section s = new Section(Lang.s(context, R.string.processor));
        String soc = Build.VERSION.SDK_INT >= 31 ? Build.SOC_MODEL : null;
        if (soc != null && !soc.isEmpty() && !"UNKNOWN".equalsIgnoreCase(soc)) {
            String name = socName(soc);
            s.add("Chip", name != null ? name + " (" + soc + ")" : (Build.SOC_MANUFACTURER + " " + soc).trim());
        }
        s.add(Lang.s(context, R.string.platform), Build.HARDWARE + (Build.BOARD.isEmpty() ? "" : " · " + Build.BOARD));
        int cores = Runtime.getRuntime().availableProcessors();
        s.add(Lang.s(context, R.string.cores), String.valueOf(cores));
        s.add(Lang.s(context, R.string.max_frequencies), cpuFrequencies(context, cores));
        StringBuilder abis = new StringBuilder();
        for (String abi : Build.SUPPORTED_ABIS) abis.append(abis.length() == 0 ? "" : ", ").append(abi);
        s.add(Lang.s(context, R.string.architecture), abis.toString());
        return s;
    }

    private static String socName(String code) {
        switch (code.toUpperCase(Locale.ROOT)) {
            case "SM8850": return "Snapdragon 8 Elite Gen 5";
            case "SM8750": return "Snapdragon 8 Elite";
            case "SM8650": return "Snapdragon 8 Gen 3";
            case "SM8550": return "Snapdragon 8 Gen 2";
            case "SM8475": return "Snapdragon 8+ Gen 1";
            case "SM8450": return "Snapdragon 8 Gen 1";
            default: return null;
        }
    }

    /** Raggruppa i core per frequenza massima, se Android lascia leggerla. */
    private static String cpuFrequencies(Context context, int cores) {
        Map<Integer, Integer> groups = new TreeMap<>((a, b) -> b - a);
        for (int i = 0; i < cores; i++) {
            String v = read("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq");
            try {
                int khz = Integer.parseInt(v.trim());
                Integer n = groups.get(khz);
                groups.put(khz, n == null ? 1 : n + 1);
            } catch (RuntimeException e) {
                // non leggibile
            }
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<Integer, Integer> g : groups.entrySet()) {
            if (out.length() > 0) out.append(" · ");
            out.append(g.getValue()).append(" × ").append(String.format(Lang.locale(context), "%.2f GHz", g.getKey() / 1e6));
        }
        return out.toString();
    }

    // ---- Memoria

    private static Section memory(Context context) throws JSONException {
        Section s = new Section(Lang.s(context, R.string.memory));
        Locale loc = Lang.locale(context);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        context.getSystemService(ActivityManager.class).getMemoryInfo(mi);
        double gib = mi.totalMem / 1073741824.0;
        s.add("RAM", marketing(gib, new int[]{2, 3, 4, 6, 8, 12, 16, 18, 24, 32}) + " GB");
        s.add(Lang.s(context, R.string.usable_ram), String.format(loc, "%.1f GB", gib));
        s.add(Lang.s(context, R.string.free_ram_now), String.format(loc, "%.1f GB", mi.availMem / 1073741824.0));
        long swap = meminfoKb("SwapTotal");
        if (swap > 0) s.add(Lang.s(context, R.string.virtual_memory_swap), String.format(loc, "%.1f GB", swap / 1048576.0));

        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        s.add(Lang.s(context, R.string.storage), marketing(fs.getTotalBytes() / 1e9, new int[]{16, 32, 64, 128, 256, 512, 1024, 2048}) + " GB");
        s.add(Lang.s(context, R.string.free_storage), String.format(loc, "%.0f GB", fs.getAvailableBytes() / 1e9));
        return s;
    }

    /** La dimensione commerciale: la prima della lista che non è più piccola di quella letta. */
    private static int marketing(double value, int[] sizes) {
        for (int size : sizes) if (value <= size) return size;
        return (int) Math.ceil(value);
    }

    private static long meminfoKb(String key) {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith(key + ":")) return Long.parseLong(line.replaceAll("[^0-9]", ""));
            }
        } catch (Exception ignored) {
            // file non leggibile
        }
        return 0;
    }

    // ---- Schermo

    private static Section display(Context context) throws JSONException {
        Section s = new Section(Lang.s(context, R.string.display));
        Display d = context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        if (d == null) return s;
        Display.Mode mode = d.getMode();
        int w = mode.getPhysicalWidth(), h = mode.getPhysicalHeight();
        s.add(Lang.s(context, R.string.resolution), w + " × " + h + " px");
        android.util.DisplayMetrics dm = context.getResources().getDisplayMetrics();
        s.add(Lang.s(context, R.string.density), dm.densityDpi + " dpi");
        if (dm.xdpi > 0 && dm.ydpi > 0) {
            double inches = Math.hypot(w / dm.xdpi, h / dm.ydpi);
            if (inches > 3.5 && inches < 12) s.add(Lang.s(context, R.string.diagonal), String.format(Lang.locale(context), "≈ %.1f″", inches));
        }
        float max = d.getRefreshRate();
        for (Display.Mode m : d.getSupportedModes()) max = Math.max(max, m.getRefreshRate());
        s.add(Lang.s(context, R.string.refresh_rate), Math.round(d.getRefreshRate()) + " Hz"
                + (Math.round(max) > Math.round(d.getRefreshRate())
                ? Lang.s(context, R.string.up_to) + Math.round(max) + " Hz)" : ""));
        return s;
    }

    // ---- Fotocamere

    private static List<String[]> cameras(Context context) {
        List<String[]> out = new ArrayList<>();
        if (cameras != null) {
            for (int i = 0; i < cameras.length(); i++) {
                JSONArray r = cameras.optJSONArray(i);
                out.add(new String[]{r.optString(0), r.optString(1)});
            }
            return out;
        }
        Map<String, String[]> found = new LinkedHashMap<>();
        try {
            CameraManager cm = context.getSystemService(CameraManager.class);
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics main = cm.getCameraCharacteristics(id);
                Set<String> physical = main.getPhysicalCameraIds();
                boolean any = false;
                for (String pid : physical) {
                    try {
                        any |= addCamera(context, found, cm.getCameraCharacteristics(pid));
                    } catch (RuntimeException e) {
                        // fotocamera fisica non accessibile alle app
                    }
                }
                if (!any) addCamera(context, found, main);
            }
        } catch (Exception e) {
            out.add(new String[]{Lang.s(context, R.string.cameras), Lang.s(context, R.string.unreadable)});
        }
        cameras = new JSONArray();
        for (String[] r : found.values()) {
            out.add(r);
            cameras.put(new JSONArray().put(r[0]).put(r[1]));
        }
        return out;
    }

    private static boolean addCamera(Context context, Map<String, String[]> found, CameraCharacteristics ch) {
        Integer facing = ch.get(CameraCharacteristics.LENS_FACING);
        Size pixels = ch.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
        SizeF sensor = ch.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        float[] focal = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        float[] apertures = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES);
        int[] ois = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
        if (pixels == null) return false;

        boolean front = facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT;
        String side = front ? Lang.s(context, R.string.front)
                : facing != null && facing == CameraCharacteristics.LENS_FACING_EXTERNAL
                ? Lang.s(context, R.string.external) : Lang.s(context, R.string.rear);
        Locale loc = Lang.locale(context);
        long mp = Math.round(pixels.getWidth() * (double) pixels.getHeight() / 1e6);
        StringBuilder text = new StringBuilder(mp + " MP");
        String kind = "";
        if (apertures != null && apertures.length > 0) {
            text.append(String.format(loc, " · f/%.1f", apertures[0]));
        }
        if (focal != null && focal.length > 0 && sensor != null && sensor.getWidth() > 0) {
            // Lunghezza focale equivalente al formato 35 mm (diagonale 43,27 mm).
            double eq = focal[0] * 43.27 / Math.hypot(sensor.getWidth(), sensor.getHeight());
            text.append(String.format(loc, " · %.0f mm", eq));
            kind = eq < 18 ? Lang.s(context, R.string.ultra_wide)
                    : eq <= 35 ? Lang.s(context, R.string.main) : Lang.s(context, R.string.telephoto);
        }
        if (ois != null) {
            for (int m : ois) {
                if (m == CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) {
                    text.append(Lang.s(context, R.string.stabilized));
                    break;
                }
            }
        }
        String label = side + (kind.isEmpty() || front ? "" : " · " + kind);
        String key = label + text;
        if (!found.containsKey(key)) found.put(key, new String[]{label, text.toString()});
        return true;
    }

    // ---- Funzioni e sensori

    private static Section features(Context context) throws JSONException {
        Section s = new Section(Lang.s(context, R.string.features_and_sensors));
        PackageManager pm = context.getPackageManager();
        List<String> link = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 30) try {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            String best = null;
            if (wifi.isWifiStandardSupported(ScanResult.WIFI_STANDARD_11BE)) best = "Wi-Fi 7";
            else if (wifi.isWifiStandardSupported(ScanResult.WIFI_STANDARD_11AX)) best = "Wi-Fi 6";
            else if (wifi.isWifiStandardSupported(ScanResult.WIFI_STANDARD_11AC)) best = "Wi-Fi 5";
            if (best != null) link.add(best);
        } catch (RuntimeException ignored) {
            // standard non verificabile
        }
        if (pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) link.add("Bluetooth LE");
        if (pm.hasSystemFeature(PackageManager.FEATURE_NFC)) link.add("NFC");
        if (pm.hasSystemFeature("android.hardware.uwb")) link.add("UWB");
        s.add(Lang.s(context, R.string.connectivity), join(link));

        List<String> bio = new ArrayList<>();
        if (pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)) bio.add(Lang.s(context, R.string.fingerprint));
        if (pm.hasSystemFeature("android.hardware.biometrics.face")) bio.add(Lang.s(context, R.string.face));
        s.add(Lang.s(context, R.string.unlock), join(bio));

        int vulkan = 0;
        for (FeatureInfo f : pm.getSystemAvailableFeatures()) {
            if (PackageManager.FEATURE_VULKAN_HARDWARE_VERSION.equals(f.name)) vulkan = Math.max(vulkan, f.version);
        }
        if (vulkan > 0) s.add("Vulkan", (vulkan >> 22) + "." + ((vulkan >> 12) & 0x3ff));
        int gl = context.getSystemService(ActivityManager.class).getDeviceConfigurationInfo().reqGlEsVersion;
        s.add("OpenGL ES", (gl >> 16) + "." + (gl & 0xffff));

        if (sensors == null) sensors = sensorNames(context);
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < sensors.length(); i++) names.append(i == 0 ? "" : ", ").append(sensors.optString(i));
        s.add(Lang.s(context, R.string.sensors), names.toString());
        return s;
    }

    private static JSONArray sensorNames(Context context) {
        SensorManager sm = context.getSystemService(SensorManager.class);
        Map<Integer, String> labels = new LinkedHashMap<>();
        labels.put(Sensor.TYPE_ACCELEROMETER, Lang.s(context, R.string.accelerometer));
        labels.put(Sensor.TYPE_GYROSCOPE, Lang.s(context, R.string.gyroscope));
        labels.put(Sensor.TYPE_MAGNETIC_FIELD, Lang.s(context, R.string.compass));
        labels.put(Sensor.TYPE_LIGHT, Lang.s(context, R.string.light));
        labels.put(Sensor.TYPE_PROXIMITY, Lang.s(context, R.string.proximity));
        labels.put(Sensor.TYPE_PRESSURE, Lang.s(context, R.string.barometer));
        labels.put(Sensor.TYPE_AMBIENT_TEMPERATURE, Lang.s(context, R.string.ambient_temperature));
        labels.put(Sensor.TYPE_RELATIVE_HUMIDITY, Lang.s(context, R.string.humidity));
        labels.put(Sensor.TYPE_STEP_COUNTER, Lang.s(context, R.string.step_counter));
        labels.put(Sensor.TYPE_HEART_RATE, Lang.s(context, R.string.heart_rate));
        JSONArray out = new JSONArray();
        for (Map.Entry<Integer, String> e : labels.entrySet()) {
            if (sm.getDefaultSensor(e.getKey()) != null) out.put(e.getValue());
        }
        out.put(sm.getSensorList(Sensor.TYPE_ALL).size() + Lang.s(context, R.string.in_total));
        return out;
    }

    // ---- Utilità

    private static String join(List<String> items) {
        StringBuilder out = new StringBuilder();
        for (String item : items) out.append(out.length() == 0 ? "" : ", ").append(item);
        return out.toString();
    }

    private static String capital(String s) {
        return s == null || s.isEmpty() ? "" : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    private static String duration(Context context, long ms) {
        long m = ms / 60000, h = m / 60, days = h / 24;
        return days > 0 ? days + Lang.s(context, R.string.d) + (h % 24) + " h" : h > 0 ? h + " h " + (m % 60) + " min" : m + " min";
    }

    private static String read(String path) {
        File f = new File(path);
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line = r.readLine();
            return line == null ? "" : line;
        } catch (Exception e) {
            return "";
        }
    }
}
