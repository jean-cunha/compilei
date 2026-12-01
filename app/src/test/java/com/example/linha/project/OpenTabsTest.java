package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

public class OpenTabsTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void encodeDecode_roundTrip() {
        List<String> paths = Arrays.asList("src/Main.java", "README.md", "a b/c.txt");
        OpenTabs.Saved saved = OpenTabs.decode(OpenTabs.encode(paths, 1));
        assertEquals(paths, saved.paths);
        assertEquals(1, saved.current);
    }

    @Test
    public void decode_garbageGivesEmptyList() {
        for (String s : new String[]{null, "", "lixo", "v2\n0\na", "v1", "v1\nx\na"}) {
            OpenTabs.Saved saved = OpenTabs.decode(s);
            assertTrue(String.valueOf(s), saved.paths.isEmpty());
            assertEquals(-1, saved.current);
        }
    }

    @Test
    public void decode_limitsCurrentToListSize() {
        OpenTabs.Saved saved = OpenTabs.decode("v1\n9\na\nb");
        assertEquals(2, saved.paths.size());
        assertEquals(1, saved.current);
    }

    @Test
    public void encode_skipsPathsWithNewlineAndKeepsCurrentRight() {
        List<String> paths = Arrays.asList("a", "b\nc", "d");
        OpenTabs.Saved saved = OpenTabs.decode(OpenTabs.encode(paths, 2));
        assertEquals(Arrays.asList("a", "d"), saved.paths);
        assertEquals(1, saved.current);
    }

    @Test
    public void resolve_refusesPathsOutsideProject() throws IOException {
        File project = tmp.newFolder("P");
        assertNull(OpenTabs.resolve(project, "../fora"));
        assertNull(OpenTabs.resolve(project, "/etc/passwd"));
        assertNotNull(OpenTabs.resolve(project, "src/Main.java"));
    }

    @Test
    public void relative_usesSlashes() throws IOException {
        File project = tmp.newFolder("P");
        assertEquals("src/Main.java", OpenTabs.relative(project, new File(project, "src/Main.java")));
    }
}
