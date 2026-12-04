package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.List;

public class ProjectsTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File projectsDir;

    @Before
    public void setUp() throws IOException {
        projectsDir = tmp.newFolder("projetos");
    }

    // ---- nomes e criação

    @Test
    public void projectNames_acceptSimpleNamesOnly() {
        assertTrue(Projects.isValidProjectName("MeuPrograma"));
        assertTrue(Projects.isValidProjectName("app_1-b"));
        assertFalse(Projects.isValidProjectName("com espaço"));
        assertFalse(Projects.isValidProjectName("a'b"));
        assertFalse(Projects.isValidProjectName("../fora"));
        assertFalse(Projects.isValidProjectName(""));
    }

    @Test
    public void create_makesMainJavaWithTemplate() throws IOException {
        File project = Projects.create(projectsDir, "Ola");
        File main = new File(project, "src/Main.java");
        assertTrue(main.isFile());
        assertTrue(Projects.readText(main).contains("public static void main"));
    }

    @Test
    public void create_rejectsDuplicateAndInvalidNames() throws IOException {
        Projects.create(projectsDir, "Ola");
        try {
            Projects.create(projectsDir, "Ola");
            fail("deveria recusar nome repetido");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Já existe"));
        }
        try {
            Projects.create(projectsDir, "com espaço");
            fail("deveria recusar nome inválido");
        } catch (IOException expected) {
            // ok
        }
    }

    @Test
    public void list_isSortedIgnoringCase() throws IOException {
        Projects.create(projectsDir, "beta");
        Projects.create(projectsDir, "Alfa");
        Projects.create(projectsDir, "gama");
        List<File> list = Projects.list(projectsDir);
        assertEquals("Alfa", list.get(0).getName());
        assertEquals("beta", list.get(1).getName());
        assertEquals("gama", list.get(2).getName());
    }

    // ---- classes e pacotes

    @Test
    public void createClass_withPackage_writesPackageLine() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File file = Projects.createClass(project, "util.Calculadora");
        assertEquals(new File(project, "src/util/Calculadora.java"), file);
        String text = Projects.readText(file);
        assertTrue(text.startsWith("package util;"));
        assertTrue(text.contains("public class Calculadora"));
    }

    @Test
    public void createClass_rejectsInvalidAndDuplicate() throws IOException {
        File project = Projects.create(projectsDir, "P");
        for (String bad : new String[]{"1abc", "a..b", "a b", "../X", ""}) {
            try {
                Projects.createClass(project, bad);
                fail("deveria recusar: " + bad);
            } catch (IOException expected) {
                // ok
            }
        }
        Projects.createClass(project, "Foo");
        try {
            Projects.createClass(project, "Foo");
            fail("deveria recusar repetida");
        } catch (IOException expected) {
            // ok
        }
    }

    @Test
    public void createPackage_makesNestedFolders() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File dir = Projects.createPackage(project, "com.exemplo.app");
        assertTrue(dir.isDirectory());
        assertEquals(new File(project, "src/com/exemplo/app"), dir);
    }

    // ---- classe principal

    @Test
    public void findMainClass_prefersOpenFileWhenItHasMain() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File other = Projects.createClass(project, "app.Outra");
        Projects.writeText(other, "package app;\npublic class Outra {\n"
                + "  public static void main(String[] a) {}\n}\n");
        assertEquals("app.Outra", Projects.findMainClass(project, other));
    }

    @Test
    public void findMainClass_fallsBackToFirstClassWithMain() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File noMain = Projects.createClass(project, "Util");
        assertEquals("Main", Projects.findMainClass(project, noMain));
    }

    @Test
    public void findMainClass_returnsNullWhenNoneHasMain() throws IOException {
        File project = Projects.create(projectsDir, "P");
        Projects.writeText(new File(project, "src/Main.java"), "public class Main {}\n");
        assertNull(Projects.findMainClass(project, null));
    }

    @Test
    public void sourceDir_fallsBackToProjectRoot() throws IOException {
        File clone = tmp.newFolder("clone");
        assertEquals(clone, Projects.sourceDir(clone));
        assertTrue(new File(clone, "src").mkdir());
        assertEquals(new File(clone, "src"), Projects.sourceDir(clone));
    }

    // ---- renomear

    @Test
    public void renameClassInCode_changesConstructorsAndUsesButNotSimilarNames() {
        String code = "public class Velha {\n  Velha() {}\n  Object o = new Velha();\n"
                + "  VelhaDois d; int minhaVelha;\n}\n";
        String out = Projects.renameClassInCode(code, "Velha", "Nova");
        assertTrue(out.contains("public class Nova {"));
        assertTrue(out.contains("  Nova() {}"));
        assertTrue(out.contains("new Nova()"));
        assertTrue(out.contains("VelhaDois d"));
        assertTrue(out.contains("minhaVelha"));
        assertFalse(Projects.renameClassInCode("class VelhaDois {}", "Velha", "Nova")
                .contains("Nova"));
    }

    @Test
    public void rename_javaFile_renamesClassAndConstructorInside() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File old = Projects.createClass(project, "Antiga");
        Projects.writeText(old, "public class Antiga {\n  Antiga() {}\n}\n");
        File renamed = Projects.rename(project, old, "Nova");
        assertFalse(old.exists());
        assertEquals("Nova.java", renamed.getName());
        String text = Projects.readText(renamed);
        assertTrue(text.contains("public class Nova"));
        assertTrue(text.contains("Nova() {}"));
    }

    @Test
    public void rename_otherFiles_acceptSimpleNames() throws IOException {
        File project = Projects.create(projectsDir, "P", Language.PYTHON);
        File py = new File(project, "main.py");
        File renamed = Projects.rename(project, py, "meu-script.py");
        assertEquals("meu-script.py", renamed.getName());
        assertTrue(renamed.isFile());
        try {
            Projects.rename(project, renamed, "x y.py");
            fail("deveria recusar espaço");
        } catch (IOException expected) {
            // ok
        }
    }

    @Test
    public void rename_javaToReservedWord_fails() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File a = Projects.createClass(project, "A");
        try {
            Projects.rename(project, a, "class");
            fail("deveria recusar palavra reservada");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("reservado"));
        }
    }

    @Test
    public void rename_package_updatesPackageLines() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File cls = Projects.createClass(project, "util.Ferramenta");
        File renamed = Projects.rename(project, cls.getParentFile(), "utils");
        File moved = new File(renamed, "Ferramenta.java");
        assertTrue(moved.isFile());
        assertTrue(Projects.readText(moved).startsWith("package utils;"));
    }

    @Test
    public void rename_rejectsExistingAndInvalidNames() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File a = Projects.createClass(project, "A");
        Projects.createClass(project, "B");
        for (String bad : new String[]{"B", "1x", "x y", "a/b"}) {
            try {
                Projects.rename(project, a, bad);
                fail("deveria recusar: " + bad);
            } catch (IOException expected) {
                // ok
            }
        }
        assertTrue(a.exists());
    }

    // ---- interface gráfica e comando de execução

    @Test
    public void usesGui_detectsSwingAndAwt() throws IOException {
        File project = Projects.create(projectsDir, "P");
        assertFalse(Projects.usesGui(project));
        Projects.writeText(new File(project, "src/Tela.java"),
                "import javax.swing.JFrame;\npublic class Tela {}\n");
        assertTrue(Projects.usesGui(project));
    }

    @Test
    public void buildRunCommand_compilesSrcAndRunsWithMemoryLimit() throws IOException {
        File project = Projects.create(projectsDir, "P");
        String cmd = Projects.buildRunCommand(project, "/root/projetos/P", "app.Main", 192, null);
        assertTrue(cmd.contains("cd '/root/projetos/P'"));
        assertTrue(cmd.contains("find src -name '*.java'"));
        assertTrue(cmd.contains("sed 's/.*/\"&\"/'"));
        assertTrue(cmd.contains("-Xmx192m"));
        assertTrue(cmd.contains("-cp \"$CP\" 'app.Main'"));
        assertFalse(cmd.contains("rm -rf build"));
        assertFalse("sem tela virtual quando não há janela", cmd.contains("Xvnc"));
    }

    @Test
    public void buildRunCommand_withScreen_startsXvncWithSize() throws IOException {
        File project = Projects.create(projectsDir, "P");
        String cmd = Projects.buildRunCommand(project, "/root/projetos/P", "Main", 256, "400x300");
        assertTrue(cmd.contains("Xvnc :1 -geometry 400x300"));
        assertTrue(cmd.contains("export DISPLAY=:1"));
    }

    @Test
    public void buildRunCommand_usesRootWhenThereIsNoSrcFolder() throws IOException {
        File clone = tmp.newFolder("clone");
        String cmd = Projects.buildRunCommand(clone, "/root/projetos/clone", "Main", 256, null);
        assertTrue(cmd.contains("find . -name '*.java'"));
        assertFalse(cmd.contains("rm -rf build"));
    }

    // ---- criação por linguagem e de arquivos

    @Test
    public void create_otherLanguage_putsEntryInRootWithoutSrc() throws IOException {
        File project = Projects.create(projectsDir, "Py", Language.PYTHON);
        assertTrue(new File(project, "main.py").isFile());
        assertFalse(new File(project, "src").exists());
        assertTrue(Projects.readText(new File(project, "main.py")).contains("input("));
    }

    @Test
    public void createFile_javaName_createsClassWithoutPackage() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File f = Projects.createFile(project, "Foo.java");
        assertEquals(new File(project, "src/Foo.java"), f);
        String text = Projects.readText(f);
        assertTrue(text.contains("public class Foo"));
        assertFalse(text.contains("package"));
    }

    @Test
    public void createFile_knownExtensions() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File py = Projects.createFile(project, "main.py");
        assertTrue(Projects.readText(py).contains("input("));
        File txt = Projects.createFile(project, "dados.txt");
        assertEquals("", Projects.readText(txt));
        File sh = Projects.createFile(project, "run.sh");
        assertTrue(Projects.readText(sh).startsWith("#!/bin/sh"));
    }

    @Test
    public void createFile_rejectsBadInput() throws IOException {
        File project = Projects.create(projectsDir, "P", Language.PYTHON);
        for (String bad : new String[]{"a/b.py", "a\\b.py", "", "semextensao", "x y.py"}) {
            try {
                Projects.createFile(project, bad);
                fail("deveria recusar: " + bad);
            } catch (IOException expected) {
                // ok
            }
        }
    }

    @Test
    public void createFile_withoutExtensionInJavaProject_createsClass() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File f = Projects.createFile(project, "util.Calculadora");
        assertEquals(new File(project, "src/util/Calculadora.java"), f);
    }

    @Test
    public void createClass_rejectsJavaKeywords() throws IOException {
        File project = Projects.create(projectsDir, "P");
        for (String bad : new String[]{"int", "util.class"}) {
            try {
                Projects.createClass(project, bad);
                fail("deveria recusar: " + bad);
            } catch (IOException expected) {
                assertTrue(expected.getMessage().contains("reservado"));
            }
        }
    }

    @Test
    public void findMainClass_ignoresCommentedMain() throws IOException {
        File project = Projects.create(projectsDir, "P");
        Projects.writeText(new File(project, "src/Main.java"),
                "public class Main {\n  // public static void main(String[] a) {}\n}\n");
        assertNull(Projects.findMainClass(project, null));
    }

    @Test
    public void isEditableText_rejectsBinaryAndHugeFiles() throws IOException {
        File text = tmp.newFile("a.txt");
        Projects.writeText(text, "olá");
        assertTrue(Projects.isEditableText(text));
        File bin = tmp.newFile("a.bin");
        Projects.writeText(bin, "ab\0cd");
        assertFalse(Projects.isEditableText(bin));
        File big = tmp.newFile("big.txt");
        try (java.io.RandomAccessFile r = new java.io.RandomAccessFile(big, "rw")) {
            r.setLength(1_000_001);
        }
        assertFalse(Projects.isEditableText(big));
    }

    @Test
    public void listFiles_skipsHiddenAndNodeModules() throws IOException {
        File project = tmp.newFolder("L");
        Projects.writeText(new File(project, "a.py"), "");
        assertTrue(new File(project, ".git").mkdir());
        Projects.writeText(new File(project, ".git/config"), "");
        assertTrue(new File(project, "node_modules").mkdir());
        Projects.writeText(new File(project, "node_modules/x.js"), "");
        java.util.List<File> out = new java.util.ArrayList<>();
        Projects.listFiles(project, out);
        assertEquals(1, out.size());
    }

    @Test
    public void delete_removesFolderTree() throws IOException {
        File project = Projects.create(projectsDir, "P");
        Projects.createClass(project, "a.b.C");
        Projects.delete(project);
        assertFalse(project.exists());
    }

    @Test
    public void createFile_unknownExtensionsBecomePlainFiles() throws IOException {
        File project = Projects.create(projectsDir, "P");
        for (String n : new String[]{"app.ts", "main.rs", "notas.log", "Main.kt"}) {
            File f = Projects.createFile(project, n);
            assertEquals(new File(project, "src/" + n), f);
            assertEquals("", Projects.readText(f));
        }
    }

    @Test
    public void createFile_qualifiedClassNeedsJavaFilesAndUppercase() throws IOException {
        File py = Projects.create(projectsDir, "Py", Language.PYTHON);
        File f = Projects.createFile(py, "util.Calculadora");
        assertEquals(new File(py, "util.Calculadora"), f);
        File java = Projects.create(projectsDir, "J");
        assertEquals(new File(java, "src/notas.log"), Projects.createFile(java, "notas.log"));
    }

    @Test
    public void listFiles_skipsPycacheAndVenv() throws IOException {
        File project = tmp.newFolder("V");
        Projects.writeText(new File(project, "a.py"), "");
        for (String d : new String[]{"__pycache__", "venv", ".venv"}) {
            assertTrue(new File(project, d).mkdir());
            Projects.writeText(new File(project, d + "/x.py"), "");
        }
        java.util.List<File> out = new java.util.ArrayList<>();
        Projects.listFiles(project, out);
        assertEquals(1, out.size());
    }

    @Test
    public void delete_doesNotFollowSymlinks() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File sibling = Projects.create(projectsDir, "Irmao");
        File link = new File(project, "link");
        try {
            java.nio.file.Files.createSymbolicLink(link.toPath(), sibling.toPath());
        } catch (UnsupportedOperationException | IOException e) {
            org.junit.Assume.assumeNoException(e);
        }
        Projects.delete(project);
        assertFalse(project.exists());
        assertTrue(new File(sibling, "src/Main.java").isFile());
    }

    @Test
    public void rename_javaToQualifiedName_isRejected() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File foo = Projects.createClass(project, "Foo");
        try {
            Projects.rename(project, foo, "util.Foo");
            fail("deveria recusar");
        } catch (IOException expected) {
            assertTrue(foo.exists());
        }
    }

    @Test
    public void rename_package_updatesImportsInOtherFiles() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File cls = Projects.createClass(project, "util.Ferramenta");
        File other = new File(project, "src/Main.java");
        Projects.writeText(other, "import util.Ferramenta;\nimport static util.Ferramenta.x;\n"
                + "import util2.Outra;\npublic class Main {}\n");
        Projects.rename(project, cls.getParentFile(), "utils");
        String text = Projects.readText(other);
        assertTrue(text.contains("import utils.Ferramenta;"));
        assertTrue(text.contains("import static utils.Ferramenta.x;"));
        assertTrue(text.contains("import util2.Outra;"));
    }

    @Test
    public void rename_nestedPackage_updatesFullName() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File cls = Projects.createClass(project, "a.b.C");
        File other = new File(project, "src/Main.java");
        Projects.writeText(other, "import a.b.C;\npublic class Main {}\n");
        File renamed = Projects.rename(project, cls.getParentFile(), "z");
        assertTrue(Projects.readText(new File(renamed, "C.java")).startsWith("package a.z;"));
        assertTrue(Projects.readText(other).contains("import a.z.C;"));
    }

    @Test
    public void rename_class_updatesReferencesInOtherFiles() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File old = Projects.createClass(project, "Antiga");
        File other = new File(project, "src/Main.java");
        Projects.writeText(other, "public class Main {\n  Antiga a = new Antiga();\n"
                + "  AntigaDois b;\n}\n");
        Projects.rename(project, old, "Nova");
        String text = Projects.readText(other);
        assertTrue(text.contains("Nova a = new Nova();"));
        assertTrue(text.contains("AntigaDois b;"));
    }

    // ---- pasta escolhida, pastas, Web e lib/

    @Test
    public void createFile_simpleClassInPackageFolder_getsPackage() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File util = Projects.createPackage(project, "util");
        File foo = Projects.createFile(project, util, "Foo.java");
        assertEquals(new File(project, "src/util/Foo.java"), foo);
        assertTrue(Projects.readText(foo).startsWith("package util;"));
    }

    @Test
    public void createFile_inRoot_createsTextFilesThereAndClassesInSrc() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File notes = Projects.createFile(project, project, "notas.md");
        assertEquals(new File(project, "notas.md"), notes);
        File foo = Projects.createFile(project, project, "Foo.java");
        assertEquals(new File(project, "src/Foo.java"), foo);
        assertFalse(Projects.readText(foo).startsWith("package"));
    }

    @Test
    public void createFile_qualifiedNameStartsFromSourceDir() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File docs = Projects.createFolder(project, project, "docs");
        File calc = Projects.createFile(project, docs, "util.Calculadora");
        assertEquals(new File(project, "src/util/Calculadora.java"), calc);
    }

    @Test
    public void createFile_rejectsFolderOutsideProject() throws IOException {
        File project = Projects.create(projectsDir, "P");
        try {
            Projects.createFile(project, projectsDir, "x.txt");
            fail("deveria recusar pasta fora do projeto");
        } catch (IOException expected) {
            // ok
        }
    }

    @Test
    public void createFolder_followsJavaRulesOnlyInsideSrc() throws IOException {
        File project = Projects.create(projectsDir, "P");
        assertTrue(Projects.createFolder(project, project, "minha-pasta").isDirectory());
        File src = new File(project, "src");
        assertEquals(new File(project, "src/a/b"), Projects.createFolder(project, src, "a.b"));
        assertTrue(new File(project, "src/a/b").isDirectory());
        try {
            Projects.createFolder(project, src, "class");
            fail("palavra reservada");
        } catch (IOException expected) {
            // ok
        }
        assertEquals(new File(project, "x/y/z"), Projects.createFolder(project, project, "x/y/z"));
        assertTrue(new File(project, "x/y/z").isDirectory());
        for (String bad : new String[]{"../fora", "a/../../b", "a\\b"}) {
            try {
                Projects.createFolder(project, project, bad);
                fail("caminho perigoso: " + bad);
            } catch (IOException expected) {
                // ok
            }
        }
        try {
            Projects.createFolder(project, project, "minha-pasta");
            fail("já existe");
        } catch (IOException expected) {
            // ok
        }
    }

    @Test
    public void create_web_makesIndexStyleAndScript() throws IOException {
        File project = Projects.create(projectsDir, "Site", Language.WEB);
        assertTrue(new File(project, "index.html").isFile());
        assertTrue(new File(project, "style.css").isFile());
        assertTrue(new File(project, "script.js").isFile());
        assertFalse(new File(project, "src").exists());
    }

    @Test
    public void buildRunCommand_putsLibJarsOnClasspath() throws IOException {
        File project = Projects.create(projectsDir, "P");
        String cmd = Projects.buildRunCommand(project, "/root/projetos/P", "Main", 256, null);
        assertTrue(cmd.contains("lib/*.jar"));
        assertEquals(2, cmd.split("-cp \"\\$CP\"", -1).length - 1);
        assertFalse(cmd.contains("rm -rf build"));
    }

    @Test
    public void createFolder_pathCreatesMiddleFoldersAndKeepsExistingOnes() throws IOException {
        File project = Projects.create(projectsDir, "P");
        File dir = Projects.createFolder(project, project, "src/main/java");
        assertEquals(new File(project, "src/main/java"), dir);
        assertTrue(dir.isDirectory());
        File again = Projects.createFolder(project, project, "src/main/resources/");
        assertEquals(new File(project, "src/main/resources"), again);
    }

    @Test
    public void findMainFile_ignoresSrcTest() throws IOException {
        File project = Projects.create(projectsDir, "P");
        new File(project, "src/Main.java").delete();
        File test = new File(project, "src/test/java/T.java");
        test.getParentFile().mkdirs();
        Projects.writeText(test, "public class T { public static void main(String[] a) {} }");
        assertNull(Projects.findMainFile(project, null));
        File main = new File(project, "src/main/java/M.java");
        main.getParentFile().mkdirs();
        Projects.writeText(main, "public class M { public static void main(String[] a) {} }");
        assertEquals(main, Projects.findMainFile(project, null));
    }

    @Test
    public void buildRunCommand_gradleCompilesOnlyMainSourcesWithWarning() throws IOException {
        File project = Projects.create(projectsDir, "G");
        Projects.writeText(new File(project, "build.gradle"), "plugins { id 'java' }");
        new File(project, "src/main/java").mkdirs();
        String cmd = Projects.buildRunCommand(project, "/root/projetos/G", "app.Main", 256, null);
        assertTrue(cmd.contains("find src/main/java -name"));
        assertTrue(cmd.contains("Gradle ainda não é suportado"));
    }
}
