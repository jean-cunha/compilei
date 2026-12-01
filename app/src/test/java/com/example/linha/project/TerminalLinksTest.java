package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class TerminalLinksTest {

    @Test
    public void findsOauthLinkInsideAnsiText() {
        String text = "\u001b[1mAbra:\u001b[0m \u001b[4mhttps://claude.ai/oauth/authorize?code=true&client_id=abc&state=x_y\u001b[0m\r\nCole o código";
        List<String> links = TerminalLinks.find(text);
        assertEquals(1, links.size());
        assertEquals("https://claude.ai/oauth/authorize?code=true&client_id=abc&state=x_y", links.get(0));
    }

    @Test
    public void stripsTrailingPunctuation() {
        List<String> links = TerminalLinks.find("veja (https://a.com/x). e https://b.com/y,");
        assertEquals(2, links.size());
        assertEquals("https://a.com/x", links.get(0));
        assertEquals("https://b.com/y", links.get(1));
    }

    @Test
    public void doesNotRepeat() {
        assertEquals(1, TerminalLinks.find("http://x.io/a http://x.io/a").size());
        assertTrue(TerminalLinks.find("nada aqui").isEmpty());
        assertTrue(TerminalLinks.find(null).isEmpty());
    }

    @Test
    public void urlAtFindsLinkUnderOffset() {
        String t = "abra https://a.com/x. ok";
        assertEquals("https://a.com/x", TerminalLinks.urlAt(t, 5));
        assertEquals("https://a.com/x", TerminalLinks.urlAt(t, 19));
        assertEquals(null, TerminalLinks.urlAt(t, 20));
        assertEquals(null, TerminalLinks.urlAt(t, 2));
    }

    @Test
    public void urlAtCellJoinsWrappedRows() {
        String[] rows = {"x https://a.com/", "oauth/aut", "nada aqui "};
        boolean[] wrap = {true, false, false};
        assertEquals("https://a.com/oauth/aut", TerminalLinks.urlAtCell(rows, wrap, 1, 3));
        assertEquals("https://a.com/oauth/aut", TerminalLinks.urlAtCell(rows, wrap, 0, 5));
        assertEquals(null, TerminalLinks.urlAtCell(rows, wrap, 2, 1));
        assertEquals(null, TerminalLinks.urlAtCell(rows, wrap, 0, 0));
    }
}
