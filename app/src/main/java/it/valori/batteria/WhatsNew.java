package it.valori.batteria;

import java.util.ArrayList;
import java.util.List;

/**
 * Le novità mostrate nella finestra dopo un aggiornamento (Java puro).
 *
 * DOVE SCRIVERE LE NOVITÀ DELLE PROSSIME VERSIONI: qui sotto, in ENTRIES. Per ogni nuova versione si aggiunge UN blocco
 * in cima all'elenco, con lo stesso versionCode e versionName di app/build.gradle e le frasi in italiano e in inglese
 * (una frase per riga dell'elenco). Non serve toccare altro: la finestra, il promemoria e il pulsante in Dettagli la usano da soli.
 * Chi salta più versioni vede i blocchi di tutte le versioni intermedie, dalla più recente alla più vecchia.
 */
final class WhatsNew {
    static final class Entry {
        final int code;
        final String version;
        private final String[] it, en;

        Entry(int code, String version, String[] it, String[] en) {
            this.code = code;
            this.version = version;
            this.it = it;
            this.en = en;
        }

        /** Le frasi nella lingua indicata ("it" o inglese per tutte le altre). */
        String[] items(String lang) {
            return "it".equals(lang) ? it : en;
        }
    }

    /** Dalla più recente alla più vecchia. */
    static final Entry[] ENTRIES = {
            new Entry(32, "2.8.9",
                    new String[]{
                            "Tutti gli slider danno ora un lieve feedback aptico a ogni valore, più marcato a 0%, 50% e 100%."},
                    new String[]{
                            "All sliders now give a light haptic tick on every value, a bit stronger at 0%, 50% and 100%."}),
            new Entry(31, "2.8.8",
                    new String[]{
                            "Widget: con l'opacità dello sfondo a 0% testi e icone diventano bianchi, in tema chiaro e scuro."},
                    new String[]{
                            "Widget: with the background opacity at 0%, text and icons turn white, in both light and dark themes."}),
            new Entry(30, "2.8.7",
                    new String[]{
                            "Nella scheda Limite, la card «Sostieni il progetto» ha ora quattro pulsanti: PayPal, Ko-fi, Telegram e TikTok."},
                    new String[]{
                            "In the Limit tab, the \"Support the project\" card now has four buttons: PayPal, Ko-fi, Telegram and TikTok."}),
            new Entry(29, "2.8.6",
                    new String[]{
                            "Voltly è il nuovo nome dell'app.",
                            "Nuovo tema Giornale: carta avorio e inchiostro nero di giorno, carta nera e inchiostro crema di notte. Segue automaticamente il tema del dispositivo.",
                            "Controllo aggiornamenti più frequente, ogni ora.",
                            "Ora puoi scaricare e installare gli aggiornamenti direttamente dall'app, senza passare da GitHub.",
                            "Se rimandi un aggiornamento o le novità, troverai un promemoria in alto nell'app.",
                            "Al primo avvio dopo un aggiornamento vedrai una finestra con le novità."},
                    new String[]{
                            "Voltly is the app's new name.",
                            "New Newspaper theme: ivory paper with black ink by day, black paper with cream ink by night. It automatically follows your device theme.",
                            "More frequent update checks, every hour.",
                            "You can now download and install updates directly in the app, without going to GitHub.",
                            "If you postpone an update or the what's new notes, a reminder will stay at the top of the app.",
                            "After an update, a what's new window will appear on first launch."}),
            new Entry(28, "2.8.5",
                    new String[]{
                            "Nuovo tema Dinamico (Material You): in Dettagli, sotto Aspetto, scegli Dinamico per usare i colori dello sfondo con Android 12 o successivo. Segue il chiaro o lo scuro del telefono; con versioni più vecchie di Android torna al tema chiaro o scuro di sistema.",
                            "La schermata Stato non mostra più «Nessuno (a batteria)»: quando il telefono non è in carica dice solo «In scarica»."},
                    new String[]{
                            "New Dynamic theme (Material You): in Details, under Appearance, choose Dynamic to use your wallpaper colors on Android 12 or later. It follows the light or dark mode of the phone, and on older Android versions it falls back to the system light or dark theme.",
                            "The Status screen no longer shows \"None (on battery)\": when the phone is not charging it just says \"Discharging\"."}),
    };

    private WhatsNew() {
    }

    /** Il blocco di una versione, o null se per quel versionCode non ci sono novità. */
    static Entry find(int code) {
        for (Entry e : ENTRIES) if (e.code == code) return e;
        return null;
    }

    /** Le novità non ancora lette: versioni dopo "read" e fino a quella installata, dalla più recente alla più vecchia. */
    static List<Entry> pending(long read, int current) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : ENTRIES) if (e.code > read && e.code <= current) out.add(e);
        out.sort((a, b) -> Integer.compare(b.code, a.code));
        return out;
    }

    /**
     * Prima installazione (e non aggiornamento): data della prima installazione e dell'ultimo aggiornamento coincidono.
     * Un minuto di tolleranza per le differenze di arrotondamento tra i due orari.
     */
    static boolean isFresh(long firstInstall, long lastUpdate) {
        return lastUpdate - firstInstall < 60_000L;
    }
}
