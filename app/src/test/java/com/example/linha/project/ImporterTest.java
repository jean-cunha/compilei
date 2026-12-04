package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ImporterTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File zip(String... namesAndText) throws IOException {
        File f = tmp.newFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(f))) {
            for (int i = 0; i < namesAndText.length; i += 2) {
                out.putNextEntry(new ZipEntry(namesAndText[i]));
                if (!namesAndText[i].endsWith("/")) {
                    out.write(namesAndText[i + 1].getBytes(StandardCharsets.UTF_8));
                }
                out.closeEntry();
            }
        }
        return f;
    }

    @Test
    public void projectName_stripsExtensionAndBranchSuffix() throws IOException {
        File dir = tmp.newFolder("projetos");
        assertEquals("meu-app", Importer.projectName("meu-app-main.zip", dir));
        assertEquals("meu-app", Importer.projectName("meu-app-master", dir));
        assertEquals("Calculadora_Avancada", Importer.projectName("Calculadora Avançada.zip", dir));
        assertEquals("projeto", Importer.projectName("...", dir));
    }

    @Test
    public void projectName_addsSuffixWhenTaken() throws IOException {
        File dir = tmp.newFolder("projetos");
        new File(dir, "app").mkdir();
        assertEquals("app_2", Importer.projectName("app-main.zip", dir));
        new File(dir, "app_2").mkdir();
        assertEquals("app_3", Importer.projectName("app", dir));
    }

    @Test
    public void projectName_isValidAndShort() throws IOException {
        File dir = tmp.newFolder("projetos");
        String name = Importer.projectName("x".repeat(100), dir);
        assertTrue(Projects.isValidProjectName(name));
        new File(dir, name).mkdir();
        assertTrue(Projects.isValidProjectName(Importer.projectName("x".repeat(100), dir)));
    }

    @Test
    public void safeEntryPath_rejectsZipSlip() {
        assertNull(Importer.safeEntryPath("../evil.txt"));
        assertNull(Importer.safeEntryPath("a/../../evil.txt"));
        assertNull(Importer.safeEntryPath("/etc/passwd"));
        assertNull(Importer.safeEntryPath("C:/Windows/x"));
        assertNull(Importer.safeEntryPath("a\\..\\..\\x"));
        assertEquals("a/b.txt", Importer.safeEntryPath("./a//b.txt"));
        assertEquals("a", Importer.safeEntryPath("a/"));
        assertEquals("", Importer.safeEntryPath("./"));
    }

    @Test
    public void commonRoot_findsSingleTopFolder() {
        assertEquals("proj-main", Importer.commonRoot(Arrays.asList(
                "proj-main/", "proj-main/a.txt", "proj-main/src/B.java", "__MACOSX/x", ".DS_Store")));
        assertNull(Importer.commonRoot(Arrays.asList("a/x.txt", "b/y.txt")));
        assertNull(Importer.commonRoot(Arrays.asList("proj/x.txt", "README.md")));
        assertNull(Importer.commonRoot(Arrays.asList("README.md")));
    }

    @Test
    public void extractZip_stripsRootAndSkipsJunk() throws IOException {
        File z = zip("proj-main/", "", "proj-main/a.txt", "oi", "proj-main/src/B.java", "x",
                "__MACOSX/proj-main/._a.txt", "lixo", "proj-main/.DS_Store", "lixo",
                "proj-main/.git/HEAD", "ref");
        File dest = tmp.newFolder("proj");
        int n = Importer.extractZip(z, dest, true, null);
        assertEquals(3, n);
        assertEquals("oi", Projects.readText(new File(dest, "a.txt")));
        assertTrue(new File(dest, "src/B.java").isFile());
        assertTrue(new File(dest, ".git/HEAD").isFile());
        assertFalse(new File(dest, ".DS_Store").exists());
        assertFalse(new File(dest, "__MACOSX").exists());
        assertFalse(new File(dest, "proj-main").exists());
    }

    @Test
    public void extractZip_withoutStripKeepsFolders() throws IOException {
        File z = zip("proj/a.txt", "oi");
        File dest = tmp.newFolder("proj");
        Importer.extractZip(z, dest, false, null);
        assertTrue(new File(dest, "proj/a.txt").isFile());
    }

    @Test
    public void extractZip_refusesZipSlipAndWritesNothing() throws IOException {
        File z = zip("ok.txt", "oi", "../fora.txt", "mau");
        File dest = tmp.newFolder("proj");
        try {
            Importer.extractZip(z, dest, true, null);
            fail("deveria recusar");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("perigoso"));
        }
        assertFalse(new File(dest, "ok.txt").exists());
        assertFalse(new File(dest.getParentFile(), "fora.txt").exists());
    }

    @Test
    public void extractZip_keepsExistingFiles() throws IOException {
        File z = zip("a.txt", "novo", "b.txt", "b");
        File dest = tmp.newFolder("proj");
        Projects.writeText(new File(dest, "a.txt"), "antigo");
        assertEquals(1, Importer.extractZip(z, dest, false, null));
        assertEquals("antigo", Projects.readText(new File(dest, "a.txt")));
    }

    @Test
    public void uniqueName_numbersBeforeExtension() throws IOException {
        File dir = tmp.newFolder("d");
        assertEquals("a.txt", Importer.uniqueName(dir, "a.txt"));
        Projects.writeText(new File(dir, "a.txt"), "");
        assertEquals("a_2.txt", Importer.uniqueName(dir, "a.txt"));
        Projects.writeText(new File(dir, "a_2.txt"), "");
        assertEquals("a_3.txt", Importer.uniqueName(dir, "a.txt"));
    }

    @Test
    public void safeName_and_cleanFileName() {
        assertNull(Importer.safeName(".."));
        assertNull(Importer.safeName("a/b"));
        assertEquals("a.txt", Importer.safeName("a.txt"));
        assertEquals("a_b.jar", Importer.cleanFileName("a/b.jar"));
        assertEquals("arquivo", Importer.cleanFileName(null));
    }
}
