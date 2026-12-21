package it.valori.batteria;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Gira in un processo avviato da Shizuku, con i permessi di adb. */
public class BatteryService extends IBatteryService.Stub {

    /** Comando fisso di lettura. */
    private static final String SCRIPT =
            // Il limite davvero impostato: il dumpsys può restare fermo a 80.
            "echo \"appProtect: $(settings get global protect_battery)\"; "
            + "echo \"appThreshold: $(settings get global battery_protection_threshold)\"; "
            + "dumpsys battery; "
            + "for f in cycle_count battery_cycle fg_asoc charge_full charge_full_design; do "
            + "v=$(cat /sys/class/power_supply/battery/$f 2>/dev/null) && echo \"sysfs $f: $v\"; "
            + "done; true";

    /**
     * Comandi fissi che cercano dove compare la batteria di un orologio (Galaxy Watch, Redmi Watch):
     * stato Bluetooth, notifiche delle app degli orologi, impostazioni e provider di dati.
     */
    private static final String WATCHES =
            "echo '== Bluetooth'; dumpsys bluetooth_manager 2>&1 | grep -i -E 'batter|watch|redmi' | head -40; "
            + "echo '== Notifiche'; dumpsys notification --noredact 2>&1 "
            + "| grep -i -E '(watch|redmi).*(batter|%)|batter.*(watch|redmi)' | head -20; "
            + "echo '== Impostazioni'; for t in system global secure; do "
            + "settings list $t 2>&1 | grep -i -E 'watch|wearable|gear|redmi' | head -15; done; "
            + "echo '== Provider'; for p in com.samsung.android.app.watchmanager com.mi.health com.xiaomi.wearable; do "
            + "echo \"-- $p\"; dumpsys package $p 2>/dev/null | grep -i -E 'authorit|Provider\\{' | head -8; done; true";

    private String design;

    @Override
    public String readBattery() {
        // La capacità di progetto non cambia: si legge una volta sola.
        if (design == null) design = shell("dumpsys batterystats | grep -m1 'Estimated battery capacity'; true");
        return shell(SCRIPT) + design;
    }

    @Override
    public String findWatches() {
        String out = shell(WATCHES);
        return out.length() > 12000 ? out.substring(0, 12000) + "\n…" : out;
    }

    /** Comandi fissi: statistiche di Android dall'ultima carica, riassunte qui. */
    @Override
    public String readUsage() {
        try {
            UsageParser parser = new UsageParser();
            feed("dumpsys -t 60 batterystats -c --charged", parser, false);
            if (!parser.hasApps()) feed("dumpsys -t 60 batterystats --charged", parser, true);
            return parser.result(System.currentTimeMillis());
        } catch (Exception e) {
            return "err," + e;
        }
    }

    private static void feed(String command, UsageParser parser, boolean text) throws Exception {
        Process p = new ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            if (text) parser.feedText(r);
            else parser.feedCheckin(r);
        } finally {
            p.destroy();
        }
    }

    /** Limite di carica della protezione batteria Samsung. 100 = nessun limite. */
    @Override
    public String setChargeLimit(int percent) {
        if (percent < 50 || percent > 100) return "Valore non valido";
        // percent è un intero: nel comando non può entrare altro.
        String script = percent == 100
                ? "settings put global protect_battery 0"
                : "settings put global battery_protection_threshold " + percent
                        + " && settings put global protect_battery 0"
                        + " && settings put global protect_battery 1";
        return shell(script).trim();
    }

    private static String shell(String script) {
        try {
            Process p = new ProcessBuilder("sh", "-c", script).redirectErrorStream(true).start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) out.append(line).append('\n');
            }
            p.waitFor();
            return out.toString();
        } catch (Exception e) {
            return "Errore: " + e;
        }
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
