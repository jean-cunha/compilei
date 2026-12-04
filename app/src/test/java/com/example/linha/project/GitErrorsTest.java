package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.util.Arrays;

public class GitErrorsTest {

    private static GitErrors.Kind k(String... lines) {
        return GitErrors.classify(Arrays.asList(lines));
    }

    @Test
    public void auth() {
        assertEquals(GitErrors.Kind.AUTH, k("remote: Invalid username or password.",
                "fatal: Authentication failed for 'https://github.com/u/r.git/'"));
        assertEquals(GitErrors.Kind.AUTH, k("fatal: could not read Username for 'https://github.com': terminal prompts disabled"));
        assertEquals(GitErrors.Kind.AUTH, k("remote: Permission to u/r.git denied to x.", "fatal: unable to access ...: The requested URL returned error: 403"));
    }

    @Test
    public void nonFastForward() {
        assertEquals(GitErrors.Kind.NON_FAST_FORWARD, k(
                " ! [rejected]        HEAD -> main (non-fast-forward)",
                "error: failed to push some refs to 'https://github.com/u/r.git'"));
        assertEquals(GitErrors.Kind.NON_FAST_FORWARD, k(" ! [rejected] main -> main (fetch first)"));
    }

    @Test
    public void repoNotFound() {
        assertEquals(GitErrors.Kind.REPO_NOT_FOUND, k("remote: Repository not found.",
                "fatal: repository 'https://github.com/u/x.git/' not found"));
        assertEquals(GitErrors.Kind.REPO_NOT_FOUND, k("fatal: 'origin' does not appear to be a git repository"));
    }

    @Test
    public void network() {
        assertEquals(GitErrors.Kind.NO_NETWORK, k("fatal: unable to access 'https://github.com/u/r.git/': Could not resolve host: github.com"));
    }

    @Test
    public void conflictAndLocalChanges() {
        assertEquals(GitErrors.Kind.CONFLICT, k("CONFLICT (content): Merge conflict in A.java",
                "Automatic merge failed; fix conflicts and then commit the result."));
        assertEquals(GitErrors.Kind.LOCAL_CHANGES, k(
                "error: Your local changes to the following files would be overwritten by merge:"));
    }

    @Test
    public void others() {
        assertEquals(GitErrors.Kind.NO_REMOTE_BRANCH, k("fatal: couldn't find remote ref main"));
        assertEquals(GitErrors.Kind.NO_COMMITS, k("error: src refspec HEAD does not match any"));
        assertEquals(GitErrors.Kind.NO_IDENTITY, k("*** Please tell me who you are."));
        assertEquals(GitErrors.Kind.NOTHING_TO_COMMIT, k("nothing to commit, working tree clean"));
        assertEquals(GitErrors.Kind.OTHER, k("alguma coisa estranha"));
    }

    @Test
    public void redactHidesTokens() {
        String r = GitErrors.redact("fatal: unable to access 'https://jean:ghp_abc123XYZ@github.com/u/r.git/'");
        assertFalse(r.contains("ghp_abc123XYZ"));
        assertFalse(r.contains("jean:"));
        assertEquals("sem segredo aqui", GitErrors.redact("sem segredo aqui"));
        assertFalse(GitErrors.redact("token ghp_abcdef").contains("abcdef"));
        assertFalse(GitErrors.redact("x github_pat_11AAA_bbb y").contains("11AAA"));
    }
}
