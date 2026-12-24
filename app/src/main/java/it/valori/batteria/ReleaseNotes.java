package it.valori.batteria;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Note della Release (campo "body" di GitHub) ripulite dal Markdown, in Java puro.
 * Il risultato è solo testo semplice: la pagina lo mostra come testo (mai come HTML), quindi niente può essere eseguito.
 */
final class ReleaseNotes {
    /** Lunghezza massima del testo mostrato. */
    static final int MAX = 2000;
    private static final int MAX_INPUT = 20000;

    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Pattern TAG = Pattern.compile("<[^>]{0,300}>");
    private static final Pattern FENCE = Pattern.compile("^\\s*(```|~~~).*$");
    private static final Pattern HEADING = Pattern.compile("^\\s{0,3}#{1,6}\\s*");
    private static final Pattern QUOTE = Pattern.compile("^\\s*>+\\s?");
    private static final Pattern BULLET = Pattern.compile("^(\\s*)[-*+]\\s+");
    private static final Pattern RULE = Pattern.compile("^\\s*([-*_]\\s*){3,}$");
    private static final Pattern TABLE_SEP = Pattern.compile("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$");
    private static final Pattern IMAGE = Pattern.compile("!\\[([^\\]]*)\\]\\([^)]*\\)");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\([^)]*\\)");
    private static final Pattern BOLD = Pattern.compile("(\\*\\*|__)(.+?)\\1");
    private static final Pattern ITALIC = Pattern.compile("(?<![\\w*])\\*(?!\\s)(.+?)(?<!\\s)\\*(?![\\w*])");
    private static final Pattern ITALIC_U = Pattern.compile("(?<![\\w_])_(?!\\s)(.+?)(?<!\\s)_(?![\\w_])");
    private static final Pattern CODE = Pattern.compile("`([^`]*)`");
    private static final Pattern STRIKE = Pattern.compile("~~(.+?)~~");
    private static final Pattern INVISIBLE = Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]");

    private ReleaseNotes() {
    }

    /** Da Markdown a testo semplice, al massimo MAX caratteri. Niente di ciò che arriva da GitHub resta come tag o comando. */
    static String clean(String body) {
        if (body == null) return "";
        String s = body.length() > MAX_INPUT ? body.substring(0, MAX_INPUT) : body;
        s = s.replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ');
        s = COMMENT.matcher(s).replaceAll("");
        s = TAG.matcher(s).replaceAll("");
        StringBuilder out = new StringBuilder();
        for (String line : s.split("\n", -1)) {
            if (FENCE.matcher(line).matches() || RULE.matcher(line).matches() || TABLE_SEP.matcher(line).matches()) continue;
            line = HEADING.matcher(line).replaceFirst("");
            line = QUOTE.matcher(line).replaceFirst("");
            Matcher b = BULLET.matcher(line);
            if (b.find()) line = b.group(1) + "\u2022 " + line.substring(b.end());
            line = IMAGE.matcher(line).replaceAll("$1");
            line = LINK.matcher(line).replaceAll("$1");
            line = BOLD.matcher(line).replaceAll("$2");
            line = ITALIC.matcher(line).replaceAll("$1");
            line = ITALIC_U.matcher(line).replaceAll("$1");
            line = CODE.matcher(line).replaceAll("$1");
            line = STRIKE.matcher(line).replaceAll("$1");
            line = line.replace('|', ' ');
            out.append(line.replaceAll("[ ]+$", "")).append('\n');
        }
        String r = out.toString();
        r = r.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&amp;", "&");
        r = INVISIBLE.matcher(r).replaceAll("");
        StringBuilder safe = new StringBuilder(r.length());
        for (int i = 0; i < r.length(); i++) {
            char c = r.charAt(i);
            if (c == '\n' || c >= 0x20 && c != 0x7f && !(c >= 0x80 && c < 0xa0)) safe.append(c);
        }
        r = safe.toString().replaceAll("\n{3,}", "\n\n").trim();
        if (r.length() > MAX) {
            int cut = MAX;
            if (Character.isHighSurrogate(r.charAt(cut - 1))) cut--;
            int nl = r.lastIndexOf('\n', cut);
            if (nl > MAX / 2) cut = nl;
            r = r.substring(0, cut).trim() + "\u2026";
        }
        return r;
    }

    /**
     * Le note nella lingua dell'app. Il testo delle Release ha una sezione inglese ("## What's new in ...") e una italiana
     * ("## Novità della ..."): si prende quella della lingua scelta, o l'altra se manca; senza sezioni si usa tutto il testo.
     * Le altre sezioni (per esempio l'elenco delle funzioni) non entrano nell'avviso.
     */
    static String forLanguage(String body, String lang) {
        if (body == null) return "";
        String text = body.replace("\r\n", "\n").replace('\r', '\n');
        List<String> it = new ArrayList<>(), en = new ArrayList<>();
        String kind = "";
        StringBuilder cur = null;
        boolean any = false;
        for (String line : text.split("\n", -1)) {
            if (line.startsWith("## ")) {
                String h = line.substring(3).trim().toLowerCase(Locale.ROOT);
                if (cur != null) add(kind, cur, it, en);
                cur = new StringBuilder();
                kind = h.startsWith("novit") ? "it" : h.matches("^what.{0,2}s new.*") ? "en" : "";
                any = true;
                continue;
            }
            if (cur != null) cur.append(line).append('\n');
        }
        if (cur != null) add(kind, cur, it, en);
        if (any) {
            List<String> pick = "it".equals(lang) ? (it.isEmpty() ? en : it) : (en.isEmpty() ? it : en);
            if (!pick.isEmpty()) return clean(String.join("\n\n", pick));
        }
        return clean(text);
    }

    private static void add(String kind, StringBuilder section, List<String> it, List<String> en) {
        if ("it".equals(kind)) it.add(section.toString());
        else if ("en".equals(kind)) en.add(section.toString());
    }
}
