package com.lsb.hrms.board;

import com.lsb.hrms.board.service.BoardHtml;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BoardHtmlTest {

    @Test
    void keepsWhatTheEditorMakes() {
        String c = BoardHtml.clean("<p style=\"text-align:center;color:red\"><b>Hi</b> <u>all</u></p>"
                + "<table><tr><td colspan=\"2\">A</td></tr></table><img src=\"/api/files/x.png\">");
        assertTrue(c.contains("<b>Hi</b>"));
        assertTrue(c.contains("text-align:center"));
        assertFalse(c.contains("color"), "other styles are dropped");
        assertTrue(c.contains("colspan=\"2\""));
        assertTrue(c.contains("<img src=\"/api/files/x.png\""));
    }

    @Test
    void dropsScriptsHandlersAndBadLinks() {
        String c = BoardHtml.clean("<script>alert(1)</script><img src=x onerror=alert(1)>"
                + "<a href=\"javascript:alert(1)\">x</a><p onclick=\"a()\">ok</p><iframe src=\"https://e.com\"></iframe>");
        assertFalse(c.toLowerCase().contains("script"));
        assertFalse(c.toLowerCase().contains("onerror"));
        assertFalse(c.toLowerCase().contains("javascript"));
        assertFalse(c.toLowerCase().contains("onclick"));
        assertFalse(c.toLowerCase().contains("iframe"));
        assertTrue(c.contains("ok"));
    }

    @Test
    void linksOpenSafelyInANewTab() {
        String c = BoardHtml.clean("<a href=\"https://kosign.com\" target=\"_blank\">site</a>");
        assertTrue(c.matches("(?s).*rel=\"(noopener noreferrer|noreferrer noopener)\".*"), c);
    }

    @Test
    void plainTextForPreviews() {
        assertEquals("Title\nA B", BoardHtml.text("<p>Title</p><table><tr><td>A</td><td>B</td></tr></table>", true));
        assertEquals("<b>", BoardHtml.text("<p>&lt;b&gt;</p>", true));
    }

    @Test
    void oldPlainPostsAreEscaped() {
        assertEquals("a &lt;b&gt;<br />c", BoardHtml.html("a <b>\nc", false));
    }

    @Test
    void addressesBecomeLinks() {
        String h = BoardHtml.html("see https://example.com/a?b=1. or mail hr@example.com", false);
        assertTrue(h.contains("<a href=\"https://example.com/a?b&#61;1\""), h);
        assertTrue(h.contains(">https://example.com/a?b&#61;1</a>."), "the full stop stays outside: " + h);
        assertTrue(h.contains("href=\"mailto:hr&#64;example.com\""), h);
        assertTrue(h.contains("noopener") && h.contains("noreferrer"), h);
        // already a link: not linked twice; attributes untouched
        String c = BoardHtml.clean("<a href=\"https://x.com\">https://x.com</a><img src=\"https://x.com/p.png\">");
        assertEquals(1, c.split("<a ").length - 1, c);
        assertTrue(c.contains("<img src=\"https://x.com/p.png\""), c);
        // no script through an address
        assertFalse(BoardHtml.html("https://e.com/\"onmouseover=alert(1)", false).contains("onmouseover=alert"));
    }

    @Test
    void emptyEditorIsEmpty() {
        assertTrue(BoardHtml.isEmpty("<p><br></p>"));
        assertFalse(BoardHtml.isEmpty("<p><img src=\"/files/a.png\"></p>"));
    }
}
