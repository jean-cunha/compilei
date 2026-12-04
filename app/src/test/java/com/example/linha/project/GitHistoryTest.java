package com.example.linha.project;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class GitHistoryTest {

    @Test
    public void parsesEntries() {
        List<GitHistory.Entry> list = GitHistory.parse(Arrays.asList(
                "a1b2c3d\u001f1700000000\u001fJean Cunha\u001fAdiciona login",
                "lixo sem separadores",
                "e4f5a6b\u001f1699990000\u001fAna\u001fMensagem com \u001f no meio"));
        assertEquals(2, list.size());
        assertEquals("a1b2c3d", list.get(0).hash);
        assertEquals(1700000000L, list.get(0).timeSeconds);
        assertEquals("Jean Cunha", list.get(0).author);
        assertEquals("Adiciona login", list.get(0).message);
        assertEquals("Mensagem com \u001f no meio", list.get(1).message);
    }

    @Test
    public void ignoresBadTimestamp() {
        assertEquals(0, GitHistory.parse(Arrays.asList("a\u001fxx\u001fb\u001fc")).size());
    }

    @Test
    public void relativeTime() {
        long now = 1_000_000_000L;
        assertEquals("agora", GitHistory.relative(now, now - 10));
        assertEquals("agora", GitHistory.relative(now, now + 500));
        assertEquals("há 5 min", GitHistory.relative(now, now - 5 * 60));
        assertEquals("há 2 h", GitHistory.relative(now, now - 2 * 3600 - 100));
        assertEquals("há 1 dia", GitHistory.relative(now, now - 86400));
        assertEquals("há 3 dias", GitHistory.relative(now, now - 3 * 86400));
        assertEquals("há 2 meses", GitHistory.relative(now, now - 65L * 86400));
        assertEquals("há 2 anos", GitHistory.relative(now, now - 800L * 86400));
    }
}
