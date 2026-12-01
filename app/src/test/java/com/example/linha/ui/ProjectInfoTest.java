package com.example.linha.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.linha.project.Language;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

public class ProjectInfoTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void predominant_picksMostFiles() {
        Map<Language, Integer> m = new EnumMap<>(Language.class);
        m.put(Language.JAVA, 2);
        m.put(Language.PYTHON, 5);
        assertEquals(Language.PYTHON, ProjectInfo.predominant(m));
    }

    @Test
    public void predominant_emptyIsNull() {
        assertNull(ProjectInfo.predominant(new EnumMap<>(Language.class)));
    }

    @Test
    public void predominant_tieGoesToEnumOrder() {
        Map<Language, Integer> m = new EnumMap<>(Language.class);
        m.put(Language.GO, 1);
        m.put(Language.JAVA, 1);
        assertEquals(Language.JAVA, ProjectInfo.predominant(m));
    }

    @Test
    public void ago_buckets() {
        long now = 10_000_000_000L;
        assertEquals("agora", ProjectInfo.ago(now, now - 30_000));
        assertEquals("há 5 min", ProjectInfo.ago(now, now - 5 * 60_000L));
        assertEquals("há 2 h", ProjectInfo.ago(now, now - 2 * 3_600_000L));
        assertEquals("há 1 dia", ProjectInfo.ago(now, now - 25 * 3_600_000L));
        assertEquals("há 3 dias", ProjectInfo.ago(now, now - 3 * 86_400_000L));
        assertEquals("há 2 meses", ProjectInfo.ago(now, now - 65 * 86_400_000L));
        assertEquals("há 1 ano", ProjectInfo.ago(now, now - 400 * 86_400_000L));
        assertEquals("agora", ProjectInfo.ago(now, now + 5000));
    }

    @Test
    public void branchFromHead_variants() {
        assertEquals("main", ProjectInfo.branchFromHead("ref: refs/heads/main\n"));
        assertEquals("feature/x", ProjectInfo.branchFromHead("ref: refs/heads/feature/x"));
        assertEquals("abcdef1", ProjectInfo.branchFromHead("abcdef1234567890\n"));
        assertNull(ProjectInfo.branchFromHead("  "));
    }

    @Test
    public void badgeText_knownAndUnknown() {
        assertEquals("JV", ProjectInfo.badgeText(Language.JAVA, "x"));
        assertEquals("C++", ProjectInfo.badgeText(Language.CPP, "x"));
        assertEquals("WEB", ProjectInfo.badgeText(Language.WEB, "x"));
        assertEquals("M", ProjectInfo.badgeText(null, "meu app"));
    }

    @Test
    public void scan_countsLanguageAndSkipsBuildDirs() throws IOException {
        File dir = tmp.newFolder("p");
        write(new File(dir, "a.py"));
        write(new File(dir, "b.py"));
        write(new File(dir, "c.java"));
        write(new File(dir, "build/x.java"));
        write(new File(dir, "build/y.java"));
        write(new File(dir, "node_modules/z.js"));
        write(new File(dir, ".git/HEAD"), "ref: refs/heads/dev\n");
        ProjectInfo info = ProjectInfo.scan(dir);
        assertEquals(Language.PYTHON, info.language);
        assertEquals(3, info.files);
        assertFalse(info.truncated);
        assertEquals("dev", info.branch);
        assertTrue(info.describe(System.currentTimeMillis()).startsWith("Python · 3 arquivos · "));
    }

    @Test
    public void scan_stopsAtLimit() throws IOException {
        File dir = tmp.newFolder("big");
        for (int i = 0; i < ProjectInfo.MAX_FILES + 10; i++) {
            write(new File(dir, "f" + i + ".c"));
        }
        ProjectInfo info = ProjectInfo.scan(dir);
        assertEquals(ProjectInfo.MAX_FILES, info.files);
        assertTrue(info.truncated);
        assertTrue(info.describe(System.currentTimeMillis()).contains("2000+ arquivos"));
    }

    @Test
    public void scan_noGit_branchNull() throws IOException {
        File dir = tmp.newFolder("q");
        write(new File(dir, "main.lua"));
        assertNull(ProjectInfo.scan(dir).branch);
    }

    private static void write(File f) throws IOException {
        write(f, "x");
    }

    private static void write(File f, String text) throws IOException {
        //noinspection ResultOfMethodCallIgnored
        f.getParentFile().mkdirs();
        java.nio.file.Files.write(f.toPath(), text.getBytes());
    }
}
