package com.example.linha.linux;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class ProotArgsTest {

    @Test
    public void ptyArgsHaveColorTermAndEndWithCommand() {
        List<String> a = ProotEnvironment.buildArgs("/lib/libproot.so", "/r", "/p",
                "xterm-256color", "echo oi");
        assertEquals("/lib/libproot.so", a.get(0));
        assertTrue(a.contains("TERM=xterm-256color"));
        assertTrue(a.contains("COLORTERM=truecolor"));
        assertTrue(a.contains("PIP_BREAK_SYSTEM_PACKAGES=1"));
        int n = a.size();
        assertEquals("/bin/sh", a.get(n - 3));
        assertEquals("-c", a.get(n - 2));
        assertEquals("echo oi", a.get(n - 1));
        assertTrue(a.contains("/p:" + ProotEnvironment.PROJECTS_IN_LINUX));
    }

    @Test
    public void dumbTermHasNoColorTerm() {
        List<String> a = ProotEnvironment.buildArgs("/x", "/r", "/p", "dumb", "ls");
        assertTrue(a.contains("TERM=dumb"));
        for (String s : a) {
            assertFalse(s.startsWith("COLORTERM"));
        }
    }

    @Test
    public void interactiveShellQuotesDirectory() {
        String cmd = ProotEnvironment.interactiveShell("/root/projetos/a b");
        assertTrue(cmd.startsWith("cd '/root/projetos/a b' 2>/dev/null; "));
        assertTrue(cmd.contains("exec /bin/bash -l"));
        assertTrue(cmd.contains("exec /bin/ash -l"));
    }
}
