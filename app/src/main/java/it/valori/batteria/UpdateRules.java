package it.valori.batteria;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;

/**
 * Regole del controllo aggiornamenti, in Java puro (nessuna classe di Android, così si possono provare anche fuori dal telefono):
 * confronto tra versioni e controllo degli indirizzi di GitHub.
 */
final class UpdateRules {
    static final String OWNER_REPO = "gipasipoca-source/Battery";
    /** Elenco delle Release: indirizzo di riserva se non c'è niente di meglio e sicuro da aprire. */
    static final String RELEASES_PAGE = "https://github.com/" + OWNER_REPO + "/releases";

    private UpdateRules() {
    }

    /** "v2.8.4" e "2.8.4" → "2.8.4". Null se non è un numero di versione (solo numeri separati da punti). */
    static String clean(String tag) {
        if (tag == null) return null;
        String s = tag.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        return s.matches("[0-9]{1,9}(\\.[0-9]{1,9})*") ? s : null;
    }

    /** Confronto numerico, parte per parte: 2.8.10 è maggiore di 2.8.9, e 2.8 è uguale a 2.8.0. Si aspetta versioni già pulite. */
    static int compare(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long p = i < x.length ? Long.parseLong(x[i]) : 0;
            long q = i < y.length ? Long.parseLong(y[i]) : 0;
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }

    /** Vero se "candidate" (tag di GitHub, con o senza v) è più recente di "installed". Versioni non valide: falso. */
    static boolean isNewer(String candidate, String installed) {
        String c = clean(candidate), i = clean(installed);
        return c != null && i != null && compare(c, i) > 0;
    }

    /** Pagina di una Release di questo repository su github.com. */
    static boolean isReleasePage(String url) {
        return inRepo(url, "releases", false);
    }

    /** Scaricamento di un APK allegato a una Release di questo repository su github.com. */
    static boolean isApkDownload(String url) {
        return inRepo(url, "releases/download", true);
    }

    private static boolean inRepo(String url, String section, boolean apk) {
        if (url == null || url.length() > 2000) return false;
        try {
            URI u = new URI(url);
            if (!"https".equalsIgnoreCase(u.getScheme()) || !"github.com".equalsIgnoreCase(u.getHost())) return false;
            if (u.getUserInfo() != null || u.getPort() != -1) return false;
            String path = u.getRawPath();
            // Niente "." e ".." nel percorso: non si può uscire dal repository.
            if (path == null || !path.equals(u.normalize().getRawPath())) return false;
            String low = path.toLowerCase(Locale.ROOT);
            if (low.contains("%2e") || low.contains("%2f") || low.contains("%5c") || low.contains("\\")) return false;
            String base = "/" + OWNER_REPO.toLowerCase(Locale.ROOT) + "/" + section;
            if (!low.startsWith(base + "/") && (apk || !low.equals(base))) return false;
            return !apk || low.endsWith(".apk");
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /**
     * Indirizzi ammessi durante lo scaricamento dell'APK: GitHub e la sua rete di distribuzione dei file (githubusercontent.com).
     * GitHub rimanda l'APK di una Release dal suo indirizzo a uno di questi: tutto il resto si rifiuta.
     */
    static boolean isDownloadRedirect(String url) {
        if (url == null || url.length() > 4000) return false;
        try {
            URI u = new URI(url);
            if (!"https".equalsIgnoreCase(u.getScheme()) || u.getUserInfo() != null || u.getPort() != -1) return false;
            String h = u.getHost();
            if (h == null) return false;
            h = h.toLowerCase(Locale.ROOT);
            return h.equals("github.com") || h.equals("githubusercontent.com") || h.endsWith(".githubusercontent.com");
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /** Per il primo indirizzo dello scaricamento: stesse regole del controllo (repository e file .apk di questa app). */
    static boolean isAllowedDownloadStep(String url, boolean first) {
        return first ? isApkDownload(url) : isDownloadRedirect(url);
    }

    /**
     * Cosa aprire per scaricare: l'APK della Release, ma solo se ce n'è uno solo e il suo indirizzo è davvero
     * di questo repository su GitHub; altrimenti la pagina della Release (html_url); altrimenti l'elenco delle Release.
     */
    static String downloadTarget(List<String> apkUrls, String htmlUrl) {
        String apk = null;
        int n = 0;
        for (String u : apkUrls) {
            if (isApkDownload(u)) {
                apk = u;
                n++;
            }
        }
        if (n == 1) return apk;
        return isReleasePage(htmlUrl) ? htmlUrl : RELEASES_PAGE;
    }
}
