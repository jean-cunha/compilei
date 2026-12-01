package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;

public class GitTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void quote_survivesApostrophesAndShellCharacters() {
        assertEquals("'abc'", Git.quote("abc"));
        assertEquals("'it'\\''s'", Git.quote("it's"));
        assertEquals("'$(rm -rf /); `x` \"y\"'", Git.quote("$(rm -rf /); `x` \"y\""));
    }

    @Test
    public void commitAll_putsMessageInsideQuotes() {
        String cmd = Git.commitAll("corrige o 'bug'; rm -rf /");
        assertTrue(cmd.contains("git commit -m 'corrige o '\\''bug'\\''; rm -rf /'"));
    }

    @Test
    public void projectNameFromUrl_handlesCommonForms() {
        assertEquals("meu-repo", Git.projectNameFromUrl("https://github.com/u/meu-repo.git"));
        assertEquals("meu-repo", Git.projectNameFromUrl("https://github.com/u/meu-repo/"));
        assertEquals("repo", Git.projectNameFromUrl("git@github.com:u/repo.git"));
        assertEquals("a_b", Git.projectNameFromUrl("https://x.com/a b"));
        assertEquals("repositorio", Git.projectNameFromUrl("   "));
    }

    @Test
    public void everyCommandEnsuresGitIsInstalledAndSafe() {
        String cmd = Git.inProject("/root/projetos/P", Git.status());
        assertTrue(cmd.contains("apk add --no-progress git"));
        assertTrue(cmd.contains("safe.directory"));
        assertTrue("sem isso os commits saem corrompidos no proot",
                cmd.contains("core.createObject rename"));
        assertTrue(cmd.contains("cd '/root/projetos/P'"));
    }

    @Test
    public void token_isSavedPrivateAndEncoded() throws IOException {
        File rootfs = tmp.newFolder("rootfs");
        assertTrue(new File(rootfs, "root").mkdir());
        assertFalse(Git.hasGitHubToken(rootfs));
        Git.saveGitHubToken(rootfs, "jean cunha", "gh p@ss/1");
        assertTrue(Git.hasGitHubToken(rootfs));
        String line = new String(java.nio.file.Files.readAllBytes(
                new File(rootfs, "root/.git-credentials").toPath()));
        assertEquals("https://jean+cunha:gh+p%40ss%2F1@github.com\n", line);
        Git.removeGitHubToken(rootfs);
        assertFalse(Git.hasGitHubToken(rootfs));
    }

    @Test
    public void isRepository_looksForGitFolder() throws IOException {
        File project = tmp.newFolder("p");
        assertFalse(Git.isRepository(project));
        assertTrue(new File(project, ".git").mkdir());
        assertTrue(Git.isRepository(project));
    }

    @Test
    public void pull_handlesUnrelatedHistoriesAndConflicts() {
        String cmd = Git.pull();
        assertTrue(cmd.contains("--allow-unrelated-histories"));
        assertTrue(cmd.contains("--no-edit"));
        assertTrue(cmd.contains("--no-rebase"));
        assertTrue(cmd.contains("git ls-files -u"));
    }

    @Test
    public void commitAll_checksNameAndEmail() {
        String cmd = Git.commitAll("x");
        assertTrue(cmd.contains("git config user.name"));
        assertTrue(cmd.contains("git config user.email"));
    }

    @Test
    public void readIdentity_printsLabelledLines() {
        String cmd = Git.readIdentity();
        assertTrue(cmd.contains("nome="));
        assertTrue(cmd.contains("email="));
    }

    @Test
    public void parseIdentity_ignoresOtherLinesAndMissingValues() {
        String[] id = Git.parseIdentity(Arrays.asList("> Instalando o git...", "nome=", "email=a@b"));
        assertEquals("", id[0]);
        assertEquals("a@b", id[1]);
        String[] none = Git.parseIdentity(Arrays.asList("lixo"));
        assertEquals("", none[0]);
        assertEquals("", none[1]);
    }

    @Test
    public void projectNameFromUrl_limitsLength() {
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < 60; i++) {
            name.append('a');
        }
        assertEquals(37, Git.projectNameFromUrl("https://github.com/u/" + name + ".git").length());
    }

    @Test
    public void clone_usesNoLocal() {
        String cmd = Git.clone("/root/projetos", "https://github.com/a/b.git", "b");
        assertTrue(cmd.contains("git clone --no-local 'https://github.com/a/b.git' 'b'"));
    }
}
