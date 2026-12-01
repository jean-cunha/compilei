package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import static com.example.linha.project.Assistants.Assistant.CLAUDE;
import static com.example.linha.project.Assistants.Assistant.CODEX;
import static com.example.linha.project.Assistants.Assistant.GEMINI;
import static com.example.linha.project.Assistants.Assistant.OPENCODE;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class AssistantsTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static String read(File f) throws IOException {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    @Test
    public void geminiInstallUsesPinnedNpmPackage() {
        String cmd = Assistants.installCommand(GEMINI, "x86_64");
        assertTrue(cmd.contains("@google/gemini-cli@0.71.1"));
        assertTrue(cmd.contains("apk add --no-progress nodejs npm"));
        assertTrue(cmd.contains("(só na primeira vez"));
        assertTrue(cmd.contains("apk update"));
        assertTrue(Assistants.installCommand(CODEX, "x86_64").contains("@openai/codex@0.172.0"));
        assertTrue(Assistants.installCommand(OPENCODE, "x86_64").contains("opencode-ai@1.19.6"));
    }

    @Test
    public void claudeInstallPicksPackageForArchitecture() {
        assertTrue(Assistants.installCommand(CLAUDE, "aarch64")
                .contains("claude-code-linux-arm64-musl-2.1.333.tgz"));
        String x64 = Assistants.installCommand(CLAUDE, "x86_64");
        assertTrue(x64.contains("claude-code-linux-x64-musl-2.1.333.tgz"));
        assertTrue(x64.contains("wget -O- "));
    }

    @Test
    public void openCommands() {
        String codex = Assistants.openCommand(CODEX, "/root/projetos/P");
        assertTrue(codex.contains("codex login --device-auth"));
        assertTrue(codex.contains("exec codex"));
        String gemini = Assistants.openCommand(GEMINI, "/root/projetos/P");
        assertTrue(gemini.contains("NO_BROWSER=true"));
        assertTrue(gemini.contains("cd '/root/projetos/P'"));
        assertTrue(Assistants.openCommand(CLAUDE, "/p").contains("exec claude"));
        assertFalse(Assistants.openCommand(CLAUDE, "/p").contains("--dangerously-skip-permissions"));
    }

    @Test
    public void projectNameWithQuoteIsQuoted() {
        String cmd = Assistants.openCommand(GEMINI, "/root/projetos/it's");
        assertTrue(cmd.contains("cd '/root/projetos/it'\\''s'"));
    }

    @Test
    public void removeCommands() {
        assertEquals("rm -f /usr/local/bin/claude", Assistants.removeCommand(CLAUDE));
        assertEquals("npm uninstall -g @google/gemini-cli", Assistants.removeCommand(GEMINI));
    }

    @Test
    public void keysAreSavedReplacedAndRemoved() throws IOException {
        File rootfs = tmp.newFolder("rootfs");
        File env = new File(rootfs, "root/.compilei/ia.env");
        assertFalse(Assistants.hasKey(rootfs, GEMINI));
        Assistants.saveKey(rootfs, GEMINI, "abc");
        Assistants.saveKey(rootfs, CODEX, "xyz");
        assertTrue(read(env).contains("export GEMINI_API_KEY='abc'"));
        assertTrue(Assistants.hasKey(rootfs, GEMINI));

        Assistants.saveKey(rootfs, GEMINI, "novo");
        String text = read(env);
        assertTrue(text.contains("export GEMINI_API_KEY='novo'"));
        assertFalse(text.contains("'abc'"));
        assertEquals(1, text.split("GEMINI_API_KEY", -1).length - 1);

        Assistants.removeKey(rootfs, GEMINI);
        text = read(env);
        assertFalse(text.contains("GEMINI_API_KEY"));
        assertTrue(text.contains("export OPENAI_API_KEY='xyz'"));
        assertFalse(Assistants.hasKey(rootfs, GEMINI));
        assertTrue(Assistants.hasKey(rootfs, CODEX));
    }

    @Test
    public void migrateLegacyMovesLineAndDeletesOldFile() throws IOException {
        File rootfs = tmp.newFolder("rootfs");
        File legacy = new File(rootfs, "root/.pocketdev-claude-env");
        assertTrue(legacy.getParentFile().mkdirs());
        Files.write(legacy.toPath(), "export ANTHROPIC_API_KEY='sk-1'\n".getBytes(StandardCharsets.UTF_8));
        Assistants.migrateLegacy(rootfs);
        assertFalse(legacy.exists());
        assertTrue(read(new File(rootfs, "root/.compilei/ia.env")).contains("export ANTHROPIC_API_KEY='sk-1'"));
        assertTrue(Assistants.hasKey(rootfs, CLAUDE));
    }
}
