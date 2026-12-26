package it.valori.batteria;

import android.view.HapticFeedbackConstants;
import android.view.View;

/**
 * Feedback aptico degli slider (il cursore della pagina e quello delle impostazioni del widget): un tick leggero di sistema
 * (CLOCK_TICK) per ogni valore cambiato dall'utente, un po' più forte (CONTEXT_CLICK) quando arriva a 0%, 50% e 100%
 * (a inizio, metà e fine per uno slider senza percentuale). Mai una vibrazione lunga; segue l'impostazione di sistema del
 * feedback al tocco. Va chiamato solo quando è l'utente a cambiare il valore: non all'apertura, non da fermo, non per cambi automatici.
 * La scelta dell'intensità è Java puro (prova a parte, con classi Android finte).
 */
final class SliderHaptics {
    private SliderHaptics() {
    }

    /** Vero se il valore è uno dei tre punti che meritano un feedback un po' più forte. */
    static boolean strong(int value, int min, int max, boolean percent) {
        if (percent) return value == 0 || value == 50 || value == 100;
        return value == min || value == max || 2 * value == min + max;
    }

    /** Un tick di sistema sulla vista, più marcato nei tre punti. Se il telefono non può vibrare non succede niente. */
    static void perform(View view, int value, int min, int max, boolean percent) {
        if (view == null) return;
        int kind = strong(value, min, max, percent) ? HapticFeedbackConstants.CONTEXT_CLICK : HapticFeedbackConstants.CLOCK_TICK;
        try {
            view.performHapticFeedback(kind);
        } catch (RuntimeException e) {
            // niente vibrazione: non è un errore
        }
    }
}
