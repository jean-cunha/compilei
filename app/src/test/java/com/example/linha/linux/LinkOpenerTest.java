package com.example.linha.linux;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class LinkOpenerTest {

    @Test
    public void parseKeepsOnlyHttpLines() {
        List<String> u = LinkOpener.parse("https://a.com/x?y=1\njavascript:alert(1)\nfile:///etc/passwd\n"
                + "http://b.io\nhttps://\nhttps://a b.com\nhttps://a.com/x?y=1\n\n");
        assertEquals(2, u.size());
        assertEquals("https://a.com/x?y=1", u.get(0));
        assertEquals("http://b.io", u.get(1));
    }

    @Test
    public void parseHandlesNullAndCrlf() {
        assertTrue(LinkOpener.parse(null).isEmpty());
        assertEquals("https://a.com", LinkOpener.parse("https://a.com\r\n").get(0));
    }

    @Test
    public void scriptQuotesArgumentAndAppendsToRequestFile() {
        String s = LinkOpener.script();
        assertTrue(s.startsWith("#!/bin/sh\n"));
        assertTrue(s.contains("url=\"$1\""));
        assertTrue(s.contains("printf '%s\\n' \"$url\" >> /root/.compilei/abrir"));
        assertTrue(s.contains("exit 0"));
        assertTrue(!s.contains("eval"));
    }
}
