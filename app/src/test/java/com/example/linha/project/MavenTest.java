package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.linha.linux.ProotEnvironment;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;

public class MavenTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File touch(File dir, String path, String text) throws IOException {
        File f = new File(dir, path);
        f.getParentFile().mkdirs();
        Projects.writeText(f, text);
        return f;
    }

    @Test
    public void detection_mavenGradleAndPlain() throws IOException {
        File m = tmp.newFolder("m");
        File g = tmp.newFolder("g");
        File k = tmp.newFolder("k");
        File both = tmp.newFolder("both");
        File plain = tmp.newFolder("plain");
        touch(m, "pom.xml", "<project/>");
        touch(g, "build.gradle", "");
        touch(k, "build.gradle.kts", "");
        touch(both, "pom.xml", "<project/>");
        touch(both, "build.gradle", "");
        assertTrue(Maven.isMaven(m));
        assertFalse(Maven.isGradle(m));
        assertTrue(Maven.isGradle(g));
        assertTrue(Maven.isGradle(k));
        assertTrue(Maven.isMaven(both));
        assertFalse(Maven.isGradle(both));
        assertFalse(Maven.isMaven(plain));
        assertFalse(Maven.isGradle(plain));
    }

    @Test
    public void template_usesJdkVersionOfTheApp() throws IOException {
        assertTrue(ProotEnvironment.JDK_PACKAGE.contains(Maven.JAVA_VERSION));
        File dir = Maven.create(tmp.newFolder("projetos"), "Meu");
        String pom = Projects.readText(new File(dir, "pom.xml"));
        assertTrue(pom.contains("<groupId>com.exemplo</groupId>"));
        assertTrue(pom.contains("<artifactId>Meu</artifactId>"));
        assertTrue(pom.contains("<maven.compiler.release>17</maven.compiler.release>"));
        File main = new File(dir, "src/main/java/com/exemplo/Main.java");
        assertTrue(main.isFile());
        Runner.Target t = Runner.find(dir, null);
        assertNotNull(t);
        assertEquals(main, t.entry);
        assertEquals("com.exemplo.Main", t.mainClass);
    }

    @Test
    public void find_ignoresSrcTestInMavenProject() throws IOException {
        File dir = Maven.create(tmp.newFolder("projetos"), "P");
        touch(dir, "src/test/java/com/exemplo/AaaTest.java",
                "package com.exemplo; public class AaaTest { public static void main(String[] a) {} }");
        assertEquals("com.exemplo.Main", Runner.find(dir, null).mainClass);
    }

    @Test
    public void command_installsDownloadsAndRuns() throws IOException {
        File dir = Maven.create(tmp.newFolder("projetos"), "P");
        Runner.Target t = Runner.find(dir, null);
        String cmd = Runner.buildCommand(dir, "/root/projetos/P", t, 384, null);
        assertTrue(cmd.contains("> Instalando o Maven (só na primeira vez)..."));
        assertTrue(cmd.contains("apk add --no-progress maven openjdk17-jdk"));
        assertTrue(cmd.contains("/tmp/apk-maven.log"));
        assertTrue(cmd.contains("> Baixando dependências do Maven (a primeira vez demora)..."));
        assertTrue(cmd.contains("mvn -B -q -DskipTests compile dependency:build-classpath "
                + "-Dmdep.outputFile=\"$B/cp.txt\""));
        assertTrue(cmd.contains("-Xmx384m"));
        assertTrue(cmd.contains("target/classes"));
        assertTrue(cmd.contains("exec java -XX:+UseSerialGC"));
        assertTrue(cmd.contains("com.exemplo.Main"));
        assertFalse(cmd.contains("javac"));
        assertFalse(cmd.contains("Xvnc"));
    }

    @Test
    public void command_withScreenKeepsVirtualScreen() throws IOException {
        File dir = Maven.create(tmp.newFolder("projetos"), "P");
        Runner.Target t = Runner.find(dir, null);
        String cmd = Runner.buildCommand(dir, "/root/projetos/P", t, 256, "800x600");
        assertTrue(cmd.contains("Xvnc"));
        assertTrue(cmd.contains("export DISPLAY=:1"));
    }

    @Test
    public void plainJavaStillUsesJavac() throws IOException {
        File dir = Projects.create(tmp.newFolder("projetos"), "P");
        Runner.Target t = Runner.find(dir, null);
        String cmd = Runner.buildCommand(dir, "/root/projetos/P", t, 256, null);
        assertTrue(cmd.contains("javac"));
        assertFalse(cmd.contains("mvn"));
    }

    @Test
    public void tree_hidesTargetOnlyInMavenProjects() throws IOException {
        File m = Maven.create(tmp.newFolder("projetos"), "P");
        new File(m, "target/classes").mkdirs();
        assertTrue(ProjectTree.isHidden(m, new File(m, "target")));
        File plain = Projects.create(tmp.newFolder("outros"), "Q");
        new File(plain, "target").mkdirs();
        assertFalse(ProjectTree.isHidden(plain, new File(plain, "target")));
        for (ProjectTree.Node n : ProjectTree.build(m, new HashSet<>(), 100)) {
            assertFalse(n.file.getName().equals("target"));
        }
    }
}
