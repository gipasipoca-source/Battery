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

    private String design;

    @Override
    public String readBattery() {
        // La capacità di progetto non cambia: si legge una volta sola.
        if (design == null) design = shell("dumpsys batterystats | grep -m1 'Estimated battery capacity'; true");
        return shell(SCRIPT) + design;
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
