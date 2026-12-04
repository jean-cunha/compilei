package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class GitSnapshotTest {

    @Test
    public void parsesAllSections() {
        List<String> lines = Arrays.asList(
                "> Instalando o git (só na primeira vez)...",
                "nome=Ana",
                "email=ana@x.com",
                "remote=https://u:tok@github.com/u/r.git",
                "@@status",
                "## main...origin/main [ahead 1]",
                " M a.java",
                "@@log",
                "abc1234\u001f1700000000\u001fAna\u001fprimeira versão");
        GitSnapshot s = GitSnapshot.parse(lines);
        assertTrue(s.hasIdentity());
        assertTrue(s.hasRemote());
        assertEquals("https://github.com/u/r.git", s.remote);
        assertEquals(1, s.status.ahead);
        assertEquals(1, s.status.changes.size());
        assertEquals(1, s.history.size());
        assertEquals("abc1234", s.history.get(0).hash);
    }

    @Test
    public void missingEverything() {
        GitSnapshot s = GitSnapshot.parse(Arrays.asList("nome=", "email=", "remote=", "@@status", "@@log"));
        assertFalse(s.hasIdentity());
        assertFalse(s.hasRemote());
        assertTrue(s.history.isEmpty());
    }

    @Test
    public void snapshotCommandNeverPrintsCredentialsFile() {
        String cmd = Git.snapshot();
        assertTrue(cmd.contains("status --porcelain=v1 -b"));
        assertTrue(cmd.contains("remote get-url origin"));
        assertFalse(cmd.contains("git-credentials"));
    }

    @Test
    public void normalizeRemoteUrl() {
        assertEquals("https://github.com/u/r", Git.normalizeRemoteUrl("  https://github.com/u/r "));
        assertEquals("https://github.com/u/r", Git.normalizeRemoteUrl("github.com/u/r"));
        assertEquals("https://github.com/u/r.git",
                Git.normalizeRemoteUrl("https://jean:ghp_x@github.com/u/r.git"));
        assertEquals("git@github.com:u/r.git", Git.normalizeRemoteUrl("git@github.com:u/r.git"));
        assertEquals("/root/remoto.git", Git.normalizeRemoteUrl("/root/remoto.git"));
        org.junit.Assert.assertNull(Git.normalizeRemoteUrl("repo"));
        org.junit.Assert.assertNull(Git.normalizeRemoteUrl("https://github.com/u r"));
        org.junit.Assert.assertNull(Git.normalizeRemoteUrl(""));
        org.junit.Assert.assertNull(Git.normalizeRemoteUrl(null));
    }
}
