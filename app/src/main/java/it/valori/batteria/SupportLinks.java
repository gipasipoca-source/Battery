package it.valori.batteria;

/**
 * Gli indirizzi dei pulsanti della card "Sostieni il progetto" (scheda Limite). Sono QUI e solo qui: la pagina manda un
 * identificativo ("paypal", "kofi", "telegram", "tiktok") e Java sceglie l'indirizzo, quindi la pagina non può aprire altro.
 * Java puro, provato con una prova a parte.
 */
final class SupportLinks {
    static final String PAYPAL = "https://www.paypal.me/SimonePola92";
    static final String KOFI = "https://ko-fi.com/simonepola";
    static final String TELEGRAM = "https://t.me/getvoltly";
    static final String TIKTOK = "https://www.tiktok.com/@voltly.app";

    private SupportLinks() {
    }

    /** L'indirizzo dell'identificativo dato, oppure null se non è uno dei quattro. */
    static String url(String id) {
        if (id == null) return null;
        switch (id) {
            case "paypal":
                return PAYPAL;
            case "kofi":
                return KOFI;
            case "telegram":
                return TELEGRAM;
            case "tiktok":
                return TIKTOK;
            default:
                return null;
        }
    }
}
