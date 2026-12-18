package it.valori.batteria;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Riassume "dumpsys batterystats -c --charged": andamento del livello e mAh per app.
 * Solo Java, senza classi Android, così si può provare sul computer.
 *
 * Uscita, una riga per dato:
 *   cap,mAh | since,epochMs | h,epochMs,livello,collegato | u,uid,mAh,pacchetto | n,righe,app
 */
final class UsageParser {
    private static final long WINDOW = 48L * 3600 * 1000;
    private static final int MAX_POINTS = 600, MAX_APPS = 30;

    private static final class Point {
        long t;
        Long offset; // null finché non si incontra un'ora di riferimento
        final int level, on;

        Point(long t, Long offset, int level, int on) {
            this.t = t;
            this.offset = offset;
            this.level = level;
            this.on = on;
        }
    }

    private final List<Point> points = new ArrayList<>();
    private final List<Point> waiting = new ArrayList<>();
    private final Map<Integer, Double> power = new HashMap<>();
    private final Map<Integer, String> names = new HashMap<>();
    private long t, since, historyLines;
    private Long offset;
    private int level = -1, on = 0, plug = -1;
    private double capacity;
    private Point last;

    /** Lettura in formato "-c" (storia del livello e consumi). */
    void feedCheckin(BufferedReader in) throws IOException {
        String line;
        while ((line = in.readLine()) != null) line(line);
    }

    /** Alcune versioni di Android danno i consumi per app solo nel testo normale. */
    void feedText(BufferedReader in) throws IOException {
        boolean inside = false;
        String line;
        while ((line = in.readLine()) != null) {
            if (line.contains("Estimated power use (mAh)")) {
                inside = true;
                continue;
            }
            if (!inside) continue;
            if (line.trim().isEmpty()) {
                inside = false;
                continue;
            }
            Matcher cap = CAPACITY.matcher(line);
            if (cap.find()) {
                if (capacity <= 0) capacity = Double.parseDouble(cap.group(1));
                continue;
            }
            Matcher m = TEXT_UID.matcher(line);
            if (m.find()) {
                int app = uid(m.group(1));
                if (app >= 0) {
                    try {
                        add(app, Double.parseDouble(m.group(2).replace(',', '.')));
                    } catch (NumberFormatException ignored) {
                        // numero illeggibile: si salta
                    }
                }
            }
        }
    }

    boolean hasApps() {
        return !power.isEmpty();
    }

    private static final Pattern CAPACITY = Pattern.compile("Capacity:\\s*([0-9]+(?:\\.[0-9]+)?)");
    private static final Pattern TEXT_UID =
            Pattern.compile("^\\s*(?:UID|Uid)\\s+(\\S+?):\\s+([0-9]+(?:[.,][0-9]+)?)");
    private static final Pattern USER_APP = Pattern.compile("u\\d+a(\\d+)");

    /** "u0a123" → 10123; "1000" → 1000; nome noto → il suo numero; sconosciuto → -1. */
    static int uid(String text) {
        Matcher m = USER_APP.matcher(text);
        if (m.matches()) return 10000 + Integer.parseInt(m.group(1));
        if (text.matches("\\d+")) return Integer.parseInt(text) % 100000;
        switch (text) {
            case "root": return 0;
            case "system": return 1000;
            case "radio": return 1001;
            case "bluetooth": return 1002;
            case "wifi": return 1010;
            case "media": return 1013;
            case "nfc": return 1027;
            default: return -1;
        }
    }

    private void add(int app, double mah) {
        Double old = power.get(app);
        power.put(app, (old == null ? 0 : old) + mah);
    }

    private void line(String line) {
        try {
            if (line.startsWith("9,h,")) {
                history(line);
                return;
            }
            String[] f = line.split(",");
            if (f.length < 6 || !f[0].equals("9")) return;
            if (f[2].equals("i") && f[3].equals("uid")) {
                int app = Integer.parseInt(f[4]) % 100000;
                if (!names.containsKey(app)) names.put(app, f[5]);
            } else if (f[2].equals("l") && f[3].equals("pwi") && f[4].equals("uid")) {
                add(Integer.parseInt(f[1]) % 100000, Double.parseDouble(f[5]));
            } else if (f[2].equals("l") && f[3].equals("pws")) {
                capacity = Double.parseDouble(f[4]);
            } else if (f[2].equals("l") && f[3].equals("bt") && f.length > 9) {
                long start = Long.parseLong(f[9]);
                if (start > 1_000_000_000_000L) since = start;
                // Capacità stimata, se il riepilogo dei consumi non la riporta.
                if (capacity <= 0 && f.length > 11) capacity = Double.parseDouble(f[11]);
            }
        } catch (NumberFormatException ignored) {
            // riga in un formato inatteso: si salta
        }
    }

    // 9,h,<ms dalla riga precedente>[:TIME:ms | :RESET:TIME:ms | :START | ,Bl=80,Bs=d,...]
    private void history(String line) {
        int i = 4, n = line.length();
        while (i < n && Character.isDigit(line.charAt(i))) i++;
        if (i == 4) return;
        t += Long.parseLong(line.substring(4, i));
        historyLines++;
        String rest = line.substring(i);
        if (rest.startsWith(":")) {
            int time = rest.indexOf("TIME:");
            if (time >= 0) {
                offset = Long.parseLong(rest.substring(time + 5).trim()) - t;
                for (Point p : waiting) p.offset = offset;
                waiting.clear();
            } else if (rest.startsWith(":START")) {
                // Riavvio: l'orologio di prima non vale più.
                offset = null;
                last = null;
            }
            return;
        }
        boolean changed = false;
        for (String item : rest.split(",")) {
            if (item.startsWith("Bl=")) {
                level = Integer.parseInt(item.substring(3));
                changed = true;
            } else if (item.startsWith("Bp=") && item.length() > 3) {
                plug = item.charAt(3) == 'n' ? 0 : 1; // n = nessun caricatore
                on = plug;
                changed = true;
            } else if (item.startsWith("Bs=") && item.length() > 3) {
                // Stato: c = in carica, d = in scarica; f/n (pieno, non in carica) dipendono dal caricatore.
                char s = item.charAt(3);
                if (s == 'c') on = 1;
                else if (s == 'd') on = 0;
                else if (plug < 0) on = s == 'f' || s == 'n' ? 1 : 0;
                changed = true;
            }
        }
        if (!changed || level < 0) return;
        if (last != null && last.level == level && last.on == on) return;
        last = new Point(t, offset, level, on);
        points.add(last);
        if (offset == null) waiting.add(last);
    }

    String result(long now) {
        // La riga finale prolunga il grafico fino all'ultimo istante registrato.
        if (last != null && t > last.t) points.add(new Point(t, offset, level, on));
        List<Point> timed = new ArrayList<>();
        Long previous = null;
        for (Point p : points) {
            if (p.offset == null) p.offset = previous;
            previous = p.offset;
            if (p.offset != null) {
                p.t += p.offset;
                timed.add(p);
            }
        }
        Collections.sort(timed, new Comparator<Point>() {
            @Override
            public int compare(Point a, Point b) {
                return Long.compare(a.t, b.t);
            }
        });
        // Ultime 48 ore, più il punto subito precedente.
        int from = 0;
        while (from + 1 < timed.size() && timed.get(from + 1).t < now - WINDOW) from++;
        List<Point> recent = timed.subList(from, timed.size());

        StringBuilder out = new StringBuilder();
        out.append("cap,").append(capacity).append('\n');
        out.append("since,").append(since).append('\n');
        int step = Math.max(1, (recent.size() + MAX_POINTS - 1) / MAX_POINTS);
        for (int i = 0; i < recent.size(); i++) {
            if (i % step != 0 && i != recent.size() - 1) continue;
            Point p = recent.get(i);
            out.append("h,").append(p.t).append(',').append(p.level).append(',').append(p.on).append('\n');
        }

        List<Map.Entry<Integer, Double>> apps = new ArrayList<>(power.entrySet());
        Collections.sort(apps, new Comparator<Map.Entry<Integer, Double>>() {
            @Override
            public int compare(Map.Entry<Integer, Double> a, Map.Entry<Integer, Double> b) {
                return Double.compare(b.getValue(), a.getValue());
            }
        });
        int count = 0;
        for (Map.Entry<Integer, Double> a : apps) {
            if (count == MAX_APPS || a.getValue() < 0.5) break;
            String name = names.get(a.getKey());
            out.append("u,").append(a.getKey()).append(',').append(a.getValue()).append(',')
                    .append(name == null ? "" : name).append('\n');
            count++;
        }
        out.append("n,").append(historyLines).append(',').append(power.size()).append('\n');
        return out.toString();
    }
}
