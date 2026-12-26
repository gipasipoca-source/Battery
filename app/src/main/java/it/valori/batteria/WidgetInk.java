package it.valori.batteria;

/**
 * Colori dei testi e delle icone del widget che dipendono dall'opacità dello sfondo (Java puro, provato con una prova a parte).
 *
 * Con l'opacità dello sfondo a 0% il widget non ha sfondo: testi e icone diventano bianchi #FFFFFF (testi secondari bianco con
 * alfa 0,85), in tema chiaro e scuro. Con l'opacità sopra 0% non si forza niente: i colori restano quelli del tema, come prima.
 * L'opacità non si applica mai al contenuto, solo al colore dello sfondo (BatteryWidget.base).
 */
final class WidgetInk {
    static final int WHITE = 0xFFFFFFFF;
    /** Bianco con alfa 0,85 (217 su 255). */
    static final int WHITE_SOFT = 0xD9FFFFFF;

    private WidgetInk() {
    }

    /** Vero se lo sfondo è del tutto trasparente (opacità 0%) e quindi testi e icone vanno forzati in bianco. */
    static boolean white(int opacityPercent) {
        return opacityPercent <= 0;
    }

    /** Colore del testo principale da impostare, oppure 0 se non si forza niente (lo danno le risorse in automatico). */
    static int text(boolean white, boolean manual, boolean night) {
        if (white) return WHITE;
        if (!manual) return 0;
        return night ? 0xFFFAFAFF : 0xFF0B0B0D;
    }

    /** Colore dei testi secondari da impostare, oppure 0 se non si forza niente. */
    static int muted(boolean white, boolean manual, boolean night) {
        if (white) return WHITE_SOFT;
        if (!manual) return 0;
        return night ? 0xFFC2C2CB : 0xFF4E4E57;
    }

    /** Colore forzato delle icone dei dispositivi (bianco), oppure 0 se non si forza niente. */
    static int icon(boolean white) {
        return white ? WHITE : 0;
    }
}
