package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ProjectTreeTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File project;

    @Before
    public void setUp() throws IOException {
        project = tmp.newFolder("P");
        touch("src/Main.java");
        touch("src/build/x.txt");
        touch("README.md");
        touch("notas/a.txt");
        touch("build/out.class");
        touch(".git/config");
        touch("node_modules/m/index.js");
    }

    private void touch(String path) throws IOException {
        File f = new File(project, path);
        //noinspection ResultOfMethodCallIgnored
        f.getParentFile().mkdirs();
        Projects.writeText(f, "x");
    }

    private List<String> names(Set<String> collapsed) {
        List<String> out = new ArrayList<>();
        for (ProjectTree.Node n : ProjectTree.build(project, collapsed, 100)) {
            out.add(n.depth + ":" + n.file.getName());
        }
        return out;
    }

    @Test
    public void build_showsRootFilesAndFoldersButHidesNoise() {
        List<String> names = names(new HashSet<>());
        assertTrue(names.contains("0:README.md"));
        assertTrue(names.contains("0:notas"));
        assertTrue(names.contains("1:a.txt"));
        assertTrue(names.contains("1:build"));
        assertFalse(names.contains("0:build"));
        assertFalse(names.contains("0:.git"));
        assertFalse(names.contains("0:node_modules"));
    }

    @Test
    public void build_foldersFirstThenFiles() {
        List<String> names = names(new HashSet<>());
        assertEquals("0:notas", names.get(0));
        assertEquals("1:a.txt", names.get(1));
        assertEquals("0:src", names.get(2));
        assertEquals("0:README.md", names.get(names.size() - 1));
    }

    @Test
    public void build_collapsedFolderIsNotOpened() {
        Set<String> collapsed = new HashSet<>();
        collapsed.add(new File(project, "notas").getAbsolutePath());
        List<String> names = names(collapsed);
        assertTrue(names.contains("0:notas"));
        assertFalse(names.contains("1:a.txt"));
    }

    @Test
    public void build_stopsAtMax() {
        assertEquals(3, ProjectTree.build(project, new HashSet<>(), 3).size());
    }

    @Test
    public void targetDir_fallsBackToSourceDir() {
        assertEquals(new File(project, "src"), ProjectTree.targetDir(project, null, null));
    }

    @Test
    public void targetDir_prefersSelectedFolderThenOpenFileFolder() {
        File notas = new File(project, "notas");
        File main = new File(project, "src/Main.java");
        assertEquals(notas, ProjectTree.targetDir(project, notas, main));
        assertEquals(new File(project, "src"), ProjectTree.targetDir(project, null, main));
        // pasta escolhida fora do projeto é ignorada
        assertEquals(new File(project, "src"),
                ProjectTree.targetDir(project, tmp.getRoot(), null));
    }

    @Test
    public void isInside_refusesEscapes() {
        assertTrue(ProjectTree.isInside(project, new File(project, "src/Main.java")));
        assertFalse(ProjectTree.isInside(project, new File(project, "../x")));
        assertFalse(ProjectTree.isInside(project, tmp.getRoot()));
    }

    @Test
    public void isHidden_buildOnlyAtRoot() {
        assertTrue(ProjectTree.isHidden(project, new File(project, "build")));
        assertFalse(ProjectTree.isHidden(project, new File(project, "src/build")));
        assertTrue(ProjectTree.isHidden(project, new File(project, ".git")));
    }
}
