package it.valori.batteria;

import java.util.List;

/**
 * Regole e stato degli aggiornamenti e delle novità, in Java puro (nessuna classe di Android: si prova anche fuori dal telefono).
 * Il telefono la usa con le preferenze (Updates), i test con una memoria finta. Il tempo ("now") lo dà sempre chi chiama.
 *
 * CONTROLLO AUTOMATICO: solo all'apertura o al ritorno in primo piano dell'app; al massimo uno ogni ora (HOUR).
 *   Se l'ultimo tentativo è fallito (di solito: niente connessione) si riprova alla prossima apertura dopo almeno 15 minuti (RETRY).
 *   Il controllo manuale (Dettagli) ignora questi limiti.
 * AVVISO ("finestra aggiornamento"): quando c'è una versione più recente. Mostrarlo equivale a "Più tardi": per quella versione non
 *   ricompare per 24 ore (POSTPONE); se ne esce una ancora più recente ricompare subito.
 * PROMEMORIA IN ALTO:
 *   - aggiornamento: finché la versione più recente è già stata mostrata (o rimandata) e non è installata;
 *   - novità: finché sono non lette e la loro finestra è già stata mostrata una volta.
 *   La × li nasconde solo per la sessione (hide/endSession).
 * NOVITÀ: lette solo con markNewsRead(); mostrata la finestra (newsShown) ma non letta = promemoria a ogni apertura.
 */
final class UpdateFlow {
    interface KV {
        long getLong(String key, long def);

        String getString(String key, String def);

        boolean getBoolean(String key, boolean def);

        void putLong(String key, long value);

        void putString(String key, String value);

        void putBoolean(String key, boolean value);
    }

    static final long HOUR = 60L * 60 * 1000, RETRY = 15L * 60 * 1000, POSTPONE = 24L * HOUR;

    private final KV kv;
    private final String installed;
    private final int code;
    private final boolean fresh;
    private boolean checking, error, hideNews, hideUpdate;

    UpdateFlow(KV kv, String installedVersion, int installedCode, boolean freshInstall) {
        this.kv = kv;
        this.installed = installedVersion;
        this.code = installedCode;
        this.fresh = freshInstall;
    }

    // ---- Regole (statiche, provabili da sole)

    /** Si può fare un controllo automatico? Un orologio spostato indietro (ultimo tentativo nel futuro) non blocca per sempre. */
    static boolean autoDue(long now, long lastAttempt, boolean lastFailed) {
        if (lastAttempt <= 0 || now < lastAttempt) return true;
        return now - lastAttempt >= (lastFailed ? RETRY : HOUR);
    }

    /** Si può mostrare di nuovo la finestra di avviso per "latest"? (postVer/postAt: ultima volta che è stata mostrata o rimandata) */
    static boolean noticeDue(String latest, String postVer, long postAt, long now) {
        if (postVer == null || postVer.isEmpty()) return true;
        if (UpdateRules.isNewer(latest, postVer)) return true;
        return now < postAt || now - postAt >= POSTPONE;
    }

    /** Il promemoria dell'aggiornamento: l'avviso per questa versione (o una più recente) è già stato mostrato. */
    static boolean updateReminder(String latest, String postVer) {
        return postVer != null && !postVer.isEmpty() && !UpdateRules.isNewer(latest, postVer);
    }

    // ---- Controllo

    /** Prova ad avviare un controllo. Falso se ce n'è già uno o, per l'automatico, se è spento o troppo presto. */
    synchronized boolean begin(boolean manual, long now) {
        if (checking) return false;
        if (!manual) {
            if (!kv.getBoolean("auto", true)) return false;
            if (!autoDue(now, kv.getLong("attempt", 0), kv.getBoolean("failed", false))) return false;
        }
        kv.putLong("attempt", now);
        checking = true;
        if (manual) error = false;
        return true;
    }

    /** Esito di un controllo; "r" nullo = fallito (l'automatico non mostra niente, il manuale mostra l'errore). */
    synchronized void finish(ReleaseInfo r, boolean manual, long now) {
        checking = false;
        if (r == null) {
            kv.putBoolean("failed", true);
            if (manual) error = true;
            return;
        }
        error = false;
        kv.putBoolean("failed", false);
        kv.putLong("checked", now);
        kv.putString("latest", r.version);
        kv.putString("target", r.target);
        kv.putString("page", r.page);
        kv.putString("published", r.published);
        kv.putString("notes", r.notes);
        kv.putLong("size", r.size);
        if (manual && UpdateRules.isNewer(r.version, installed)) {
            // Chi cerca a mano lo vede già: da ora è "noto", quindi resta il promemoria e la finestra non ricompare per 24 ore.
            kv.putString("postVer", r.version);
            kv.putLong("postAt", now);
        }
    }

    /** Dopo un errore di avvio (es. nessun thread libero) si toglie lo stato "in corso" senza mostrare niente. */
    synchronized void abort() {
        checking = false;
    }

    void setAuto(boolean on) {
        kv.putBoolean("auto", on);
    }

    // ---- Avviso di aggiornamento

    /** La finestra di avviso è stata mostrata (o l'utente ha premuto Più tardi): per 24 ore non si ripete per questa versione. */
    synchronized void noticeShown(String version, long now) {
        if (version == null || version.isEmpty()) return;
        kv.putString("postVer", version);
        kv.putLong("postAt", now);
    }

    // ---- Novità

    private long readCode() {
        long r = kv.getLong("newsRead", -1);
        if (r < 0) {
            // Primo accesso a questa informazione: prima installazione = niente da leggere; aggiornamento da una versione senza finestra = tutto da leggere.
            r = fresh ? code : 0;
            kv.putLong("newsRead", r);
            if (fresh) kv.putLong("newsShown", code);
        }
        List<WhatsNew.Entry> p = WhatsNew.pending(r, code);
        if (p.isEmpty() && r < code) {
            // Per queste versioni non ci sono novità scritte: niente da leggere e nessun promemoria a vuoto.
            r = code;
            kv.putLong("newsRead", r);
        }
        return r;
    }

    /** La finestra delle novità è stata mostrata: se non verrà letta resta il promemoria. */
    synchronized void newsShown() {
        if (!WhatsNew.pending(readCode(), code).isEmpty()) kv.putLong("newsShown", code);
    }

    /** L'utente ha premuto "Ho capito": novità lette, anche per il promemoria. */
    synchronized void markNewsRead() {
        kv.putLong("newsRead", code);
        kv.putLong("newsShown", code);
    }

    // ---- Sessione: la × dei promemoria

    synchronized void hide(String kind) {
        if ("news".equals(kind)) hideNews = true;
        else if ("update".equals(kind)) hideUpdate = true;
    }

    /** L'app è uscita dal primo piano: alla prossima apertura i promemoria tornano. */
    synchronized void endSession() {
        hideNews = false;
        hideUpdate = false;
    }

    // ---- Stato per la pagina

    String latest() {
        return kv.getString("latest", "");
    }

    /** Indirizzo dell'APK da scaricare (solo se è davvero un APK di questo repository), altrimenti stringa vuota. */
    String apkUrl() {
        String t = kv.getString("target", "");
        return UpdateRules.isApkDownload(t) ? t : "";
    }

    long apkSize() {
        return kv.getLong("size", 0);
    }

    /** La pagina della Release (ripiego): sempre un indirizzo di questo repository su github.com. */
    String page() {
        String p = kv.getString("page", "");
        if (UpdateRules.isReleasePage(p)) return p;
        String t = kv.getString("target", "");
        return UpdateRules.isReleasePage(t) ? t : UpdateRules.RELEASES_PAGE;
    }

    synchronized boolean updateAvailable() {
        return kv.getLong("checked", 0) > 0 && UpdateRules.isNewer(kv.getString("latest", ""), installed);
    }

    synchronized boolean newsWindowDue() {
        long r = readCode();
        return !WhatsNew.pending(r, code).isEmpty() && kv.getLong("newsShown", 0) < code;
    }

    synchronized boolean newsReminder() {
        long r = readCode();
        return !hideNews && !WhatsNew.pending(r, code).isEmpty() && kv.getLong("newsShown", 0) >= code;
    }

    synchronized boolean updateNoticeDue(long now) {
        return updateAvailable() && noticeDue(kv.getString("latest", ""), kv.getString("postVer", ""), kv.getLong("postAt", 0), now);
    }

    synchronized boolean updateReminder() {
        return !hideUpdate && updateAvailable() && updateReminder(kv.getString("latest", ""), kv.getString("postVer", ""));
    }

    /**
     * Tutto lo stato per la pagina, in JSON. status: none (mai controllato), uptodate, available, error;
     * "available" si ricalcola ogni volta: se nel frattempo l'app è stata aggiornata torna "uptodate".
     * news.items: le novità non lette (dalla più recente) oppure, se tutte lette, quelle della versione installata.
     */
    synchronized String stateJson(long now, String lang, String downloadJson) {
        long checked = kv.getLong("checked", 0);
        String latest = kv.getString("latest", "");
        boolean available = updateAvailable();
        String status = error ? "error" : checked == 0 ? "none" : available ? "available" : "uptodate";
        long read = readCode();
        List<WhatsNew.Entry> pending = WhatsNew.pending(read, code);
        boolean unread = !pending.isEmpty();
        List<WhatsNew.Entry> shown = pending;
        if (!unread) {
            WhatsNew.Entry cur = WhatsNew.find(code);
            shown = cur == null ? new java.util.ArrayList<WhatsNew.Entry>() : java.util.Collections.singletonList(cur);
        }
        StringBuilder items = new StringBuilder("[");
        for (int i = 0; i < shown.size(); i++) {
            WhatsNew.Entry e = shown.get(i);
            if (i > 0) items.append(',');
            items.append("{\"v\":").append(q(e.version)).append(",\"t\":[");
            String[] t = e.items(lang);
            for (int k = 0; k < t.length; k++) items.append(k > 0 ? "," : "").append(q(t[k]));
            items.append("]}");
        }
        items.append(']');
        String notes = available ? ReleaseNotes.forLanguage(kv.getString("notes", ""), lang) : "";
        return "{\"version\":" + q(installed) + ",\"code\":" + code
                + ",\"auto\":" + kv.getBoolean("auto", true)
                + ",\"checking\":" + checking
                + ",\"status\":" + q(status)
                + ",\"available\":" + available
                + ",\"latest\":" + q(latest)
                + ",\"published\":" + q(kv.getString("published", ""))
                + ",\"checked\":" + checked
                + ",\"apk\":" + (apkUrl().isEmpty() ? "false" : "true")
                + ",\"notes\":" + q(notes)
                + ",\"notice\":" + q(updateNoticeDue(now) ? latest : "")
                + ",\"news\":{\"has\":" + (WhatsNew.find(code) != null) + ",\"unread\":" + unread
                + ",\"due\":" + (unread && kv.getLong("newsShown", 0) < code)
                + ",\"v\":" + q(shown.isEmpty() ? installed : shown.get(0).version)
                + ",\"items\":" + items + "}"
                + ",\"remind\":{\"news\":" + newsReminder() + ",\"update\":" + updateReminder() + "}"
                + ",\"dl\":" + (downloadJson == null || downloadJson.isEmpty() ? "{\"s\":\"idle\",\"pct\":0,\"err\":\"\",\"fails\":0}" : downloadJson)
                + "}";
    }

    /** Testo JSON tra virgolette, con tutto ciò che potrebbe rompere la stringa o la riga escluso. */
    static String q(String s) {
        if (s == null) s = "";
        StringBuilder b = new StringBuilder(s.length() + 2).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') b.append("\\\"");
            else if (c == '\\') b.append("\\\\");
            else if (c == '\n') b.append("\\n");
            else if (c < 0x20 || c == 0x7f || c == '\u2028' || c == '\u2029' || c == '<' || c == '>') b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }
}
