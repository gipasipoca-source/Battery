package it.valori.batteria;

import java.util.Locale;

/**
 * Tema Dinamico (Material You, Android 12 o superiore): da una tavolozza di sistema (accent1, accent2, neutral1 e neutral2,
 * 13 toni ciascuna) ricava i valori delle STESSE variabili CSS usate dai temi chiaro, scuro e Amoled.
 * Il chiaro o scuro è quello del sistema. I colori si correggono finché testo, valori e pulsanti restano leggibili;
 * se con quella tavolozza non è possibile (o se i colori mancano) il risultato è nullo e la pagina ripiega su chiaro o scuro di sistema.
 *
 * Classe senza Android: la lettura delle risorse sta in MainActivity, qui solo le regole (e si prova con un programma a parte).
 */
final class DynamicColors {
    /** Gruppi della tavolozza di sistema. */
    static final int ACCENT1 = 0, ACCENT2 = 1, NEUTRAL1 = 2, NEUTRAL2 = 3, GROUPS = 4;
    /** Toni di Android: 0, 10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000 (dal più chiaro al più scuro). */
    static final int T0 = 0, T10 = 1, T50 = 2, T100 = 3, T200 = 4, T300 = 5, T400 = 6, T500 = 7, T600 = 8, T700 = 9, T800 = 10,
            T900 = 11, T1000 = 12, TONES = 13;

    private static final int WHITE = 0xFFFFFFFF, BLACK = 0xFF000000;
    /** Da Android 12 (API 31) i colori di sistema esistono. */
    static final int MIN_SDK = 31;

    /** Dove si leggono i colori di sistema (in MainActivity: le risorse android.R.color.system_*). */
    interface Source {
        int color(int group, int tone) throws Exception;
    }

    /** Colori scelti, uno per variabile CSS (ARGB). */
    static final class Result {
        final boolean night;
        final int bg, card, text, label, muted, line, edge, glass, sel, track, accent;

        Result(boolean night, int bg, int card, int text, int label, int muted, int line, int edge, int glass, int sel, int track,
               int accent) {
            this.night = night;
            this.bg = bg;
            this.card = card;
            this.text = text;
            this.label = label;
            this.muted = muted;
            this.line = line;
            this.edge = edge;
            this.glass = glass;
            this.sel = sel;
            this.track = track;
            this.accent = accent;
        }

        /** Per la pagina: {"night":bool,"vars":{"--bg":"#rrggbb",...}}; i nomi sono quelli già usati dal CSS. */
        String json() {
            return "{\"night\":" + night + ",\"vars\":{"
                    + "\"--bg\":\"" + css(bg) + "\",\"--card\":\"" + css(card) + "\",\"--text\":\"" + css(text) + "\","
                    + "\"--muted\":\"" + css(muted) + "\",\"--label\":\"" + css(label) + "\",\"--line\":\"" + css(line) + "\","
                    + "\"--edge\":\"" + css(edge) + "\",\"--glass\":\"" + css(glass) + "\",\"--sel\":\"" + css(sel) + "\","
                    + "\"--track\":\"" + css(track) + "\",\"--accent\":\"" + css(accent) + "\"}}";
        }
    }

    private DynamicColors() {
    }

    /**
     * Colori dinamici per questo telefono, o null se non ci sono: Android prima della 12, una risorsa che manca o dà errore,
     * una tavolozza strana (vuota, trasparente, al contrario) o che non permette testi leggibili.
     */
    static Result forDevice(int sdkInt, Source source, boolean night) {
        if (sdkInt < MIN_SDK || source == null) return null;
        try {
            int[][] p = new int[GROUPS][TONES];
            for (int g = 0; g < GROUPS; g++) {
                for (int t = 0; t < TONES; t++) p[g][t] = source.color(g, t);
            }
            return build(p, night);
        } catch (Exception | LinkageError e) {
            return null;
        }
    }

    /** p[gruppo][tono], colori ARGB. Null se la tavolozza non è valida o non si riesce a renderla leggibile. */
    static Result build(int[][] p, boolean night) {
        if (!valid(p)) return null;
        int bg, card, text, label, muted, line, track, sel, glassBase, edgeBase, glass, edge;
        if (!night) {
            bg = p[NEUTRAL1][T50];
            card = p[NEUTRAL1][T10];
            track = p[NEUTRAL2][T100];
            line = p[NEUTRAL2][T100];
            sel = p[ACCENT2][T100];
            text = p[NEUTRAL1][T900];
            label = p[NEUTRAL1][T800];
            muted = p[NEUTRAL2][T700];
            glassBase = p[NEUTRAL1][T10];
            edgeBase = p[NEUTRAL1][T0];
            glass = withAlpha(glassBase, 0.92);
            edge = withAlpha(edgeBase, 0.9);
        } else {
            card = p[NEUTRAL1][T900];
            bg = mix(card, BLACK, 0.55);
            track = p[NEUTRAL2][T800];
            line = p[NEUTRAL2][T800];
            sel = p[ACCENT2][T700];
            text = p[NEUTRAL1][T100];
            label = p[NEUTRAL1][T200];
            muted = p[NEUTRAL2][T200];
            glassBase = p[NEUTRAL1][T800];
            edgeBase = p[NEUTRAL1][T100];
            glass = withAlpha(glassBase, 0.93);
            edge = withAlpha(edgeBase, 0.08);
        }
        // Dove si appoggiano i testi: pagina, schede, tracce, selezione e barra flottante (sopra pagina o scheda).
        int[] surfaces = {bg, card, track, sel, over(glass, bg), over(glass, card)};
        int[] onPage = {bg, card, track, over(glass, bg), over(glass, card)};

        text = readable(text, night, 7.0, surfaces);
        label = readable(label, night, 4.5, onPage);
        muted = readable(muted, night, 4.5, onPage);
        if (text == 0 || label == 0 || muted == 0) return null;

        int accent = pickAccent(p, night, bg, card, track, over(glass, bg));
        if (accent == 0) return null;

        Result r = new Result(night, bg, card, text, label, muted, line, edge, glass, sel, track, accent);
        return verify(r) ? r : null;
    }

    // ---- Accento: serve sia come colore di testo/valore sulle schede sia come fondo di pulsanti con testo bianco.

    /** Soglia del bianco sull'accento: 4,5 nel chiaro; 3 nello scuro, dove l'accento deve restare abbastanza chiaro per il testo. */
    private static double whiteMin(boolean night) {
        return night ? 3.0 : 4.5;
    }

    private static boolean accentOk(int a, boolean night, int bg, int card, int track, int glass) {
        return contrast(a, card) >= 4.5 && contrast(a, bg) >= 4.5 && contrast(a, glass) >= 3.0
                && contrast(a, track) >= 3.0 && contrast(WHITE, a) >= whiteMin(night);
    }

    private static int pickAccent(int[][] p, boolean night, int bg, int card, int track, int glass) {
        int[] tones = night ? new int[]{T300, T400, T200, T500, T600} : new int[]{T600, T500, T700, T800, T400};
        for (int t : tones) {
            if (accentOk(p[ACCENT1][t], night, bg, card, track, glass)) return p[ACCENT1][t];
        }
        // Nessun tono va bene (tavolozza molto chiara o molto scura): si schiarisce o scurisce un tono centrale a piccoli passi.
        int base = p[ACCENT1][night ? T400 : T600];
        for (int k = 2; k <= 100; k += 2) {
            int up = mix(base, WHITE, k / 100.0), down = mix(base, BLACK, k / 100.0);
            if (accentOk(up, night, bg, card, track, glass)) return up;
            if (accentOk(down, night, bg, card, track, glass)) return down;
        }
        return 0;
    }

    /** Sposta il colore verso il bianco (scuro) o il nero (chiaro) finché ha il contrasto minimo su tutti i fondi; 0 se non basta. */
    private static int readable(int c, boolean night, double min, int[] on) {
        for (int k = 0; k <= 100; k += 4) {
            int x = mix(c, night ? WHITE : BLACK, k / 100.0);
            if (okOn(x, min, on)) return x;
        }
        return 0;
    }

    private static boolean okOn(int fg, double min, int[] on) {
        for (int b : on) {
            if (contrast(fg, b) < min) return false;
        }
        return true;
    }

    /** Controllo finale, indipendente da come si sono scelti i colori. */
    private static boolean verify(Result r) {
        int g1 = over(r.glass, r.bg), g2 = over(r.glass, r.card);
        return okOn(r.text, 7.0, new int[]{r.bg, r.card, r.track, r.sel, g1, g2})
                && okOn(r.label, 4.5, new int[]{r.bg, r.card, r.track, g1, g2})
                && okOn(r.muted, 4.5, new int[]{r.bg, r.card, r.track, g1, g2})
                && accentOk(r.accent, r.night, r.bg, r.card, r.track, g1);
    }

    // ---- Tavolozza valida?

    private static boolean valid(int[][] p) {
        if (p == null || p.length != GROUPS) return false;
        for (int[] g : p) {
            if (g == null || g.length != TONES) return false;
            for (int c : g) {
                if ((c >>> 24) != 0xFF) return false; // i colori di sistema sono opachi
            }
        }
        // I neutri vanno dal chiaro (tono 0) allo scuro (tono 1000): se sono al contrario o piatti la tavolozza non è affidabile.
        for (int g = NEUTRAL1; g <= NEUTRAL2; g++) {
            if (lum(p[g][T10]) - lum(p[g][T900]) < 0.3) return false;
        }
        return true;
    }

    // ---- Colori

    static double lum(int c) {
        return 0.2126 * lin((c >> 16) & 0xFF) + 0.7152 * lin((c >> 8) & 0xFF) + 0.0722 * lin(c & 0xFF);
    }

    private static double lin(int v) {
        double s = v / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    /** Contrasto WCAG tra due colori opachi (da 1 a 21). */
    static double contrast(int a, int b) {
        double x = lum(a), y = lum(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    private static int withAlpha(int c, double alpha) {
        return ((int) Math.round(alpha * 255) << 24) | (c & 0xFFFFFF);
    }

    /** Colore semitrasparente sopra un fondo opaco. */
    private static int over(int fg, int bg) {
        double a = (fg >>> 24) / 255.0;
        return mix(bg, 0xFF000000 | fg, a);
    }

    private static String css(int c) {
        int a = c >>> 24;
        if (a == 0xFF) return String.format(Locale.ROOT, "#%06x", c & 0xFFFFFF);
        return String.format(Locale.ROOT, "rgba(%d,%d,%d,%s)", (c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF,
                String.format(Locale.ROOT, "%.2f", a / 255.0));
    }
}
