package com.lsb.hrms.board.service;

import org.owasp.html.CssSchema;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Formatted post content. Only what the editor makes is kept: paragraphs, bold / italic / underline /
 * strike-through, text alignment, lists, links (http, https, mailto; open in a new tab), pictures (http, https or
 * our own /files/ path) and tables. Scripts, event handlers, other styles and everything else are dropped.
 */
public final class BoardHtml {

    private static final PolicyFactory POLICY = new HtmlPolicyBuilder()
            .allowElements("p", "br", "div", "span", "b", "strong", "i", "em", "u", "s", "strike", "del",
                    "ul", "ol", "li", "blockquote", "h2", "h3", "a", "img",
                    "table", "thead", "tbody", "tfoot", "tr", "th", "td", "caption", "colgroup", "col")
            .allowStyling(CssSchema.withProperties(Set.of("text-align")))
            .allowUrlProtocols("http", "https", "mailto")
            .allowAttributes("href").onElements("a")
            .requireRelsOnLinks("noopener", "noreferrer")
            .allowAttributes("target").matching(Pattern.compile("_blank")).onElements("a")
            .allowAttributes("src").matching(Pattern.compile("(?i)(https?://|/)[^\\s\"'<>]*")).onElements("img")
            .allowAttributes("alt", "width", "height").onElements("img")
            .allowAttributes("colspan", "rowspan").matching(Pattern.compile("\\d{1,3}")).onElements("td", "th")
            .toFactory();

    private static final Pattern BLOCK_END = Pattern.compile("(?i)</(p|div|li|tr|h2|h3|blockquote|table)>|<br\\s*/?>");
    private static final Pattern CELL_END = Pattern.compile("(?i)</(td|th)>");
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    /** a web or e-mail address in escaped text (no quotes or angle brackets can be in it) */
    private static final Pattern ADDRESS = Pattern.compile(
            "(?i)\\b(https?://[^\\s<>\"']+[^\\s<>\"'.,;:!?)\\]]|[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+)");

    private BoardHtml() {
    }

    public static String clean(String html) {
        return html == null ? "" : POLICY.sanitize(linkify(html)).trim();
    }

    /**
     * Web and e-mail addresses written as plain text become links (opening in a new tab). Text already inside a
     * link, and tag attributes, are left alone.
     */
    static String linkify(String html) {
        StringBuilder out = new StringBuilder();
        int i = 0, inLink = 0;
        while (i < html.length()) {
            int lt = html.indexOf('<', i);
            String text = lt < 0 ? html.substring(i) : html.substring(i, lt);
            out.append(inLink > 0 ? text : links(text));
            if (lt < 0) break;
            int gt = html.indexOf('>', lt);
            if (gt < 0) { out.append(html.substring(lt)); break; }
            String tag = html.substring(lt, gt + 1);
            String lower = tag.toLowerCase();
            if (lower.startsWith("<a ") || lower.equals("<a>")) inLink++;
            else if (lower.startsWith("</a")) inLink = Math.max(0, inLink - 1);
            out.append(tag);
            i = gt + 1;
        }
        return out.toString();
    }

    private static String links(String text) {
        java.util.regex.Matcher m = ADDRESS.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String a = m.group(1);
            String href = a.contains("@") && !a.toLowerCase().startsWith("http") ? "mailto:" + a : a;
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
                    "<a href=\"" + href + "\" target=\"_blank\">" + a + "</a>"));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Plain text from post content, for previews, search and notifications. */
    public static String text(String content, boolean html) {
        if (content == null) return "";
        if (!html) return content;
        String s = CELL_END.matcher(clean(content)).replaceAll(" ");
        s = BLOCK_END.matcher(s).replaceAll("\n");
        s = TAG.matcher(s).replaceAll("");
        s = s.replace("&nbsp;", " ").replace("&#160;", " ").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&#34;", "\"").replace("&quot;", "\"").replace("&#39;", "'").replace("&#64;", "@")
                .replace("&#43;", "+").replace("&#61;", "=").replace("&#96;", "`").replace("&amp;", "&");
        return s.replaceAll("[ \\t]+\n", "\n").replaceAll("\n{3,}", "\n\n").trim();
    }

    /** Content ready to show as HTML: formatted posts cleaned again, plain ones escaped with line breaks. */
    public static String html(String content, boolean html) {
        if (content == null) return "";
        if (html) return clean(content);
        String e = content.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
        // through the cleaner too, so addresses become safe links
        return clean(e.replace("\r\n", "\n").replace("\n", "<br>"));
    }

    /** Whether formatted content has anything in it (text, a picture or a table). */
    public static boolean isEmpty(String html) {
        String c = clean(html);
        return text(c, true).isBlank() && !c.contains("<img") && !c.contains("<table");
    }
}
