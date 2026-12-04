package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class GitStatusTest {

    @Test
    public void branchWithUpstreamAheadAndBehind() {
        GitStatus s = GitStatus.parse(Arrays.asList("## main...origin/main [ahead 2, behind 1]"));
        assertEquals("main", s.branch);
        assertEquals("origin/main", s.upstream);
        assertEquals(2, s.ahead);
        assertEquals(1, s.behind);
        assertTrue(s.hasCommits);
        assertTrue(s.changes.isEmpty());
    }

    @Test
    public void onlyAheadOrOnlyBehind() {
        GitStatus a = GitStatus.parse(Arrays.asList("## dev...origin/dev [ahead 3]"));
        assertEquals(3, a.ahead);
        assertEquals(0, a.behind);
        GitStatus b = GitStatus.parse(Arrays.asList("## dev...origin/dev [behind 12]"));
        assertEquals(0, b.ahead);
        assertEquals(12, b.behind);
    }

    @Test
    public void branchWithoutUpstream() {
        GitStatus s = GitStatus.parse(Arrays.asList("## feature/x"));
        assertEquals("feature/x", s.branch);
        assertNull(s.upstream);
        assertEquals(0, s.ahead);
    }

    @Test
    public void upstreamGone() {
        GitStatus s = GitStatus.parse(Arrays.asList("## main...origin/main [gone]"));
        assertTrue(s.upstreamGone);
        assertEquals(0, s.ahead);
    }

    @Test
    public void newRepositoryHasNoCommits() {
        GitStatus s = GitStatus.parse(Arrays.asList("## No commits yet on main", "?? a.txt"));
        assertEquals("main", s.branch);
        assertFalse(s.hasCommits);
        assertEquals(1, s.changes.size());
        GitStatus old = GitStatus.parse(Arrays.asList("## Initial commit on master"));
        assertEquals("master", old.branch);
        assertFalse(old.hasCommits);
    }

    @Test
    public void detachedHead() {
        GitStatus s = GitStatus.parse(Arrays.asList("## HEAD (no branch)"));
        assertTrue(s.detached);
    }

    @Test
    public void classifiesChanges() {
        GitStatus s = GitStatus.parse(Arrays.asList(
                "## main",
                "?? novo.txt",
                " M mod.java",
                "M  staged.java",
                "MM both.java",
                " D apagado.java",
                "D  apagado2.java",
                "A  adicionado.java",
                "R  velho.java -> novo.java",
                "UU conflito.java",
                "AA conflito2.java",
                "!! ignorado.class"));
        assertEquals(10, s.changes.size());
        assertEquals(GitStatus.Kind.NEW, s.changes.get(0).kind);
        assertEquals("novo.txt", s.changes.get(0).path);
        assertEquals(GitStatus.Kind.MODIFIED, s.changes.get(1).kind);
        assertEquals(GitStatus.Kind.MODIFIED, s.changes.get(2).kind);
        assertEquals(GitStatus.Kind.MODIFIED, s.changes.get(3).kind);
        assertEquals(GitStatus.Kind.DELETED, s.changes.get(4).kind);
        assertEquals(GitStatus.Kind.DELETED, s.changes.get(5).kind);
        assertEquals(GitStatus.Kind.NEW, s.changes.get(6).kind);
        GitStatus.Change r = s.changes.get(7);
        assertEquals(GitStatus.Kind.RENAMED, r.kind);
        assertEquals("novo.java", r.path);
        assertEquals("velho.java", r.oldPath);
        assertEquals(GitStatus.Kind.CONFLICT, s.changes.get(8).kind);
        assertEquals(GitStatus.Kind.CONFLICT, s.changes.get(9).kind);
        assertEquals(2, s.conflictCount());
    }

    @Test
    public void quotedPathsAreUnquoted() {
        GitStatus s = GitStatus.parse(Arrays.asList("## main", "?? \"com \\\"aspas\\\".txt\""));
        assertEquals("com \"aspas\".txt", s.changes.get(0).path);
    }

    @Test
    public void pathsWithSpacesComeQuoted() {
        GitStatus s = GitStatus.parse(Arrays.asList("## main", "?? \"b c.txt\""));
        assertEquals("b c.txt", s.changes.get(0).path);
    }

    @Test
    public void emptyInput() {
        GitStatus s = GitStatus.parse(Collections.<String>emptyList());
        assertTrue(s.changes.isEmpty());
        assertEquals("", s.branch);
    }

    @Test
    public void prettyRemote() {
        assertEquals("github.com/usuario/repo", GitStatus.prettyRemote("https://github.com/usuario/repo.git"));
        assertEquals("github.com/u/r", GitStatus.prettyRemote("https://github.com/u/r/"));
        assertEquals("github.com/u/r", GitStatus.prettyRemote("git@github.com:u/r.git"));
        assertEquals("github.com/u/r", GitStatus.prettyRemote("https://user:ghp_SEGREDO@github.com/u/r.git"));
        assertEquals("/root/remoto", GitStatus.prettyRemote("/root/remoto.git"));
        assertNull(GitStatus.prettyRemote(""));
        assertNull(GitStatus.prettyRemote(null));
    }

    @Test
    public void stripCredentialsRemovesUserInfo() {
        assertEquals("https://github.com/u/r.git",
                GitStatus.stripCredentials("https://u:tok@github.com/u/r.git"));
        assertEquals("https://github.com/u/r.git",
                GitStatus.stripCredentials("https://github.com/u/r.git"));
        assertEquals("git@github.com:u/r.git", GitStatus.stripCredentials("git@github.com:u/r.git"));
    }
}
