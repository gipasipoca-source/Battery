package it.valori.batteria;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Gira in un processo avviato da Shizuku, con i permessi di adb. */
public class BatteryService extends IBatteryService.Stub {

    /** Comando fisso, sola lettura: l'app non può far eseguire altro. */
    private static final String SCRIPT = "dumpsys battery; "
            + "for f in cycle_count battery_cycle fg_asoc charge_full charge_full_design; do "
            + "v=$(cat /sys/class/power_supply/battery/$f 2>/dev/null) && echo \"sysfs $f: $v\"; "
            + "done; true";

    @Override
    public String readBattery() {
        try {
            Process p = new ProcessBuilder("sh", "-c", SCRIPT).redirectErrorStream(true).start();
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
