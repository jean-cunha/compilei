package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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
        assertTrue(cmd.contains("mvn -B -DskipTests -Dstyle.color=never compile "
                + "dependency:build-classpath -Dmdep.includeScope=runtime "
                + "-Dmdep.outputFile=\"$B/cp.txt\""));
        assertFalse(cmd.contains("mvn -B -q"));
        assertTrue(cmd.contains("set -o pipefail"));
        assertTrue(cmd.contains("baixado: %s"));
        assertTrue(cmd.contains("-Xmx384m"));
        assertTrue(cmd.contains("target/classes"));
        assertTrue(cmd.contains("exec java -XX:+UseSerialGC"));
        assertTrue(cmd.contains("com.exemplo.Main"));
        assertFalse(cmd.contains("javac -encoding"));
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

    // ---- pom em subpasta, multi-módulo, Spring Boot, versão do Java ----

    private static String springApp(String pkg, String cls) {
        return "package " + pkg + ";\n"
                + "@org.springframework.boot.autoconfigure.SpringBootApplication\n"
                + "public class " + cls + " { public static void main(String[] a) {} }\n";
    }

    private static final String SPRING_APP = springApp("demo", "App");

    @Test
    public void requiredJava_readsPropertiesPluginAndSpringParent() {
        assertEquals(0, Maven.requiredJava("<project/>"));
        assertEquals(21, Maven.requiredJava("<project><properties><java.version>21</java.version></properties></project>"));
        assertEquals(8, Maven.requiredJava("<properties><maven.compiler.source>1.8</maven.compiler.source>"
                + "<maven.compiler.target>1.8</maven.compiler.target></properties>"));
        assertEquals(25, Maven.requiredJava("<properties><java.version>21</java.version>"
                + "<maven.compiler.release>25</maven.compiler.release></properties>"));
        assertEquals(21, Maven.requiredJava("<properties><v>21</v><maven.compiler.release>${v}"
                + "</maven.compiler.release></properties>"));
        assertEquals(21, Maven.requiredJava("<build><plugins><plugin><groupId>org.apache.maven.plugins</groupId>"
                + "<artifactId>maven-compiler-plugin</artifactId><configuration><release>21</release>"
                + "</configuration></plugin></plugins></build>"));
        assertEquals(11, Maven.requiredJava("<build><plugins><plugin>"
                + "<artifactId>maven-compiler-plugin</artifactId><configuration><source>11</source>"
                + "<target>11</target></configuration></plugin></plugins></build>"));
        assertEquals(17, Maven.requiredJava("<parent><groupId>org.springframework.boot</groupId>"
                + "<artifactId>spring-boot-starter-parent</artifactId><version>3.5.0</version></parent>"));
        assertEquals(21, Maven.requiredJava("<parent><artifactId>spring-boot-starter-parent</artifactId></parent>"
                + "<properties><java.version>21</java.version></properties>"));
    }

    @Test
    public void requiredJava_ignoresComments() {
        assertEquals(17, Maven.requiredJava("<properties><!-- <java.version>25</java.version> -->"
                + "<java.version>17</java.version></properties>"));
        assertEquals(0, Maven.requiredJava("<!--\n<properties><java.version>21</java.version></properties>\n-->"));
    }

    @Test
    public void jdkFor_picksSmallestEnough() {
        assertEquals(17, Maven.jdkFor(0));
        assertEquals(17, Maven.jdkFor(8));
        assertEquals(17, Maven.jdkFor(17));
        assertEquals(21, Maven.jdkFor(18));
        assertEquals(21, Maven.jdkFor(21));
        assertEquals(25, Maven.jdkFor(22));
        assertEquals(25, Maven.jdkFor(25));
        assertEquals(0, Maven.jdkFor(26));
    }

    @Test
    public void springBootTemplate_hasEverythingToRun() throws IOException {
        File projetos = tmp.newFolder("projetos");
        File dir = Maven.createSpringBoot(projetos, "Web");
        String pom = Projects.readText(new File(dir, "pom.xml"));
        assertTrue(pom.contains("<artifactId>spring-boot-starter-parent</artifactId>"));
        assertTrue(pom.contains("<version>3."));
        assertTrue(pom.contains("<artifactId>spring-boot-starter-web</artifactId>"));
        assertTrue(pom.contains("<java.version>17</java.version>"));
        assertEquals(17, Maven.requiredJava(pom));
        assertTrue(Maven.isSpringBoot(pom));
        String app = Projects.readText(new File(dir, "src/main/java/com/exemplo/Aplicacao.java"));
        assertTrue(app.contains("@SpringBootApplication"));
        String ctl = Projects.readText(new File(dir, "src/main/java/com/exemplo/OlaController.java"));
        assertTrue(ctl.contains("@RestController"));
        assertTrue(ctl.contains("@GetMapping(\"/\")"));
        assertTrue(ctl.contains("Olá do Spring Boot no Compilei!"));
        String props = Projects.readText(new File(dir, "src/main/resources/application.properties"));
        assertTrue(props.contains("server.port=8080"));
        assertTrue(props.contains("spring.main.banner-mode=console"));
        Runner.Target t = Runner.find(dir, null);
        assertEquals("com.exemplo.Aplicacao", t.mainClass);
        try {
            Maven.createSpringBoot(projetos, "Web");
            org.junit.Assert.fail();
        } catch (IOException expected) {
            // já existe
        }
    }

    @Test
    public void springBoot_commandHasMinimumMemoryAndFilter() throws IOException {
        File dir = Maven.createSpringBoot(tmp.newFolder("projetos"), "Web");
        Runner.Target t = Runner.find(dir, null);
        String small = Runner.buildCommand(dir, "/root/projetos/Web", t, 256, null);
        assertTrue(small.contains("exec java -XX:+UseSerialGC -XX:TieredStopAtLevel=1 "
                + "-Dspring.output.ansi.enabled=never -Xmx512m -cp"));
        assertTrue(small.contains("export JAVA_HOME=/usr/lib/jvm/java-17-openjdk"));
        assertTrue(small.contains("export PATH=\"$JAVA_HOME/bin:$PATH\""));
        assertTrue(small.contains("-Xmx512m' &&"));
        assertFalse(small.contains(" -pl "));
        assertTrue(small.contains("while IFS= read -r l"));
        String big = Runner.buildCommand(dir, "/root/projetos/Web", t, 1024, null);
        assertTrue(big.contains("-Xmx1024m -cp"));
        assertFalse(big.contains("-Xmx512m -cp"));
    }

    @Test
    public void plainMaven_keepsConfiguredMemory() throws IOException {
        File dir = Maven.create(tmp.newFolder("projetos"), "P");
        String cmd = Runner.buildCommand(dir, "/root/projetos/P", Runner.find(dir, null), 256, null);
        assertTrue(cmd.contains("-Xmx256m -cp"));
        assertFalse(cmd.contains("spring.output.ansi"));
    }

    @Test
    public void pomInSubfolder_isFoundAndRunFromThere() throws IOException {
        File repo = tmp.newFolder("repo");
        touch(repo, "README.md", "x");
        File pom = touch(repo, "backend/pom.xml", "<project><parent>"
                + "<artifactId>spring-boot-starter-parent</artifactId></parent></project>");
        File app = touch(repo, "backend/src/main/java/demo/App.java", SPRING_APP);
        touch(repo, "backend/src/test/java/demo/AaaTest.java",
                "package demo; public class AaaTest { public static void main(String[] a) {} }");
        touch(repo, "backend/src/main/java/demo/Outra.java",
                "package demo; public class Outra { public static void main(String[] a) {} }");
        for (File open : new File[]{null, new File(repo, "README.md"), pom}) {
            Runner.Target t = Runner.find(repo, open);
            assertEquals(app, t.entry);
            assertEquals("demo.App", t.mainClass);
            assertEquals(new File(repo, "backend"), t.module.dir);
        }
        String cmd = Runner.buildCommand(repo, "/root/projetos/repo",
                Runner.find(repo, null), 256, null);
        assertTrue(cmd.contains("cd '/root/projetos/repo/backend' && B="));
        assertTrue(cmd.contains("mvn -B"));
        assertFalse(cmd.contains("javac -encoding"));
        assertTrue(cmd.contains("-Xmx512m -cp"));
    }

    @Test
    public void springApplicationBeatsOtherMains_andOpenFileWins() throws IOException {
        File dir = tmp.newFolder("p");
        touch(dir, "pom.xml", "<project/>");
        touch(dir, "src/main/java/a/Aaa.java",
                "package a; public class Aaa { public static void main(String[] x) {} }");
        File app = touch(dir, "src/main/java/z/Zzz.java", springApp("z", "Zzz"));
        assertEquals(app, Runner.find(dir, null).entry);
        File other = new File(dir, "src/main/java/a/Aaa.java");
        assertEquals(other, Runner.find(dir, other).entry);
        // arquivo sem main: volta para a classe Spring
        File helper = touch(dir, "src/main/java/a/Ajuda.java", "package a; public class Ajuda {}");
        assertEquals(app, Runner.find(dir, helper).entry);
    }

    @Test
    public void commentedSpringAnnotationDoesNotCount() throws IOException {
        File dir = tmp.newFolder("p");
        touch(dir, "pom.xml", "<project/>");
        File aaa = touch(dir, "src/main/java/a/Aaa.java", "package a;\n// @SpringBootApplication\n"
                + "public class Aaa { public static void main(String[] x) {} }");
        touch(dir, "src/main/java/b/Bbb.java", springApp("b", "Bbb"));
        assertEquals("b.Bbb", Runner.find(dir, null).mainClass);
        assertFalse(Maven.hasSpringBootApplication(Projects.readText(aaa)));
    }

    @Test
    public void mainInSrcTest_isNeverChosen() throws IOException {
        File dir = tmp.newFolder("p");
        touch(dir, "pom.xml", "<project/>");
        File test = touch(dir, "src/test/java/a/AaaTest.java",
                "package a; public class AaaTest { public static void main(String[] x) {} }");
        assertNull(Runner.find(dir, null));
        File main = touch(dir, "src/main/java/a/Zzz.java",
                "package a; public class Zzz { public static void main(String[] x) {} }");
        assertEquals(main, Runner.find(dir, null).entry);
        assertEquals(main, Runner.find(dir, test).entry);
    }

    @Test
    public void multiModule_runsFromParentWithPlAm() throws IOException {
        File repo = tmp.newFolder("repo");
        touch(repo, "pom.xml", "<project><packaging>pom</packaging>"
                + "<!-- <modules><module>fantasma</module></modules> -->"
                + "<modules><module>core</module><module>web</module></modules></project>");
        touch(repo, "core/pom.xml", "<project/>");
        touch(repo, "core/src/main/java/lib/Util.java", "package lib; public class Util {}");
        touch(repo, "web/pom.xml", "<project><parent><artifactId>spring-boot-starter-parent</artifactId>"
                + "</parent></project>");
        File app = touch(repo, "web/src/main/java/demo/App.java", SPRING_APP);
        Runner.Target t = Runner.find(repo, null);
        assertEquals(app, t.entry);
        assertEquals(new File(repo, "web"), t.module.dir);
        assertEquals(repo, t.module.runDir);
        assertEquals("web", t.module.pl);
        String cmd = Runner.buildCommand(repo, "/root/projetos/repo", t, 256, null);
        assertTrue(cmd.contains("cd '/root/projetos/repo' && B="));
        assertTrue(cmd.contains("-pl 'web' -am compile"));
        assertTrue(cmd.contains("cd '/root/projetos/repo/web' || exit 1;"));
        // aberto o arquivo de um módulo sem main: ainda acha a aplicação
        File util = new File(repo, "core/src/main/java/lib/Util.java");
        assertEquals(app, Runner.find(repo, util).entry);
    }

    @Test
    public void nestedModule_findsTopmostAggregator() throws IOException {
        File repo = tmp.newFolder("repo");
        touch(repo, "pom.xml", "<project><modules><module>services</module></modules></project>");
        touch(repo, "services/pom.xml", "<project><modules><module>api/pom.xml</module></modules></project>");
        touch(repo, "services/api/pom.xml", "<project/>");
        File main = touch(repo, "services/api/src/main/java/A.java",
                "public class A { public static void main(String[] a) {} }");
        Maven.Module m = Maven.findModule(repo, main);
        assertEquals(new File(repo, "services/api"), m.dir);
        assertEquals(repo, m.runDir);
        assertEquals("services/api", m.pl);
    }

    @Test
    public void moduleNotListedByParent_runsAlone() throws IOException {
        File repo = tmp.newFolder("repo");
        touch(repo, "pom.xml", "<project><modules><module>outro</module></modules></project>");
        touch(repo, "web/pom.xml", "<project/>");
        File main = touch(repo, "web/src/main/java/A.java",
                "public class A { public static void main(String[] a) {} }");
        Maven.Module m = Maven.findModule(repo, main);
        assertEquals(new File(repo, "web"), m.dir);
        assertEquals(new File(repo, "web"), m.runDir);
        assertNull(m.pl);
    }

    @Test
    public void pomBelow_limitedToThreeLevelsAndSkipsBuildFolders() throws IOException {
        File repo = tmp.newFolder("repo");
        touch(repo, "node_modules/x/pom.xml", "<project/>");
        touch(repo, "target/y/pom.xml", "<project/>");
        touch(repo, ".git/z/pom.xml", "<project/>");
        touch(repo, "build/w/pom.xml", "<project/>");
        touch(repo, "a/b/c/d/pom.xml", "<project/>");
        assertTrue(Maven.findPomDirsBelow(repo).isEmpty());
        touch(repo, "a/b/c/pom.xml", "<project/>");
        assertEquals(new File(repo, "a/b/c"), Maven.findPomDirsBelow(repo).get(0));
        touch(repo, "z/pom.xml", "<project/>");
        assertEquals(new File(repo, "z"), Maven.findPomDirsBelow(repo).get(0));
    }

    @Test
    public void javaWithoutPomAnywhere_staysJavac() throws IOException {
        File dir = Projects.create(tmp.newFolder("projetos"), "P");
        touch(dir, "docs/ideias.txt", "x");
        Runner.Target t = Runner.find(dir, null);
        assertNull(t.module);
        String cmd = Runner.buildCommand(dir, "/root/projetos/P", t, 256, null);
        assertTrue(cmd.contains("javac"));
        assertFalse(cmd.contains("mvn"));
        File notes = touch(dir, "docs/notas.txt", "x");
        assertNull(Runner.find(dir, notes).module);
    }

    @Test
    public void openMainOutsideAnyModule_usesJavacEvenWithPomElsewhere() throws IOException {
        File repo = tmp.newFolder("repo");
        touch(repo, "tools/pom.xml", "<project/>");
        File main = touch(repo, "src/Main.java", "public class Main { public static void main(String[] a) {} }");
        Runner.Target t = Runner.find(repo, main);
        assertEquals(main, t.entry);
        assertNull(t.module);
    }

    @Test
    public void javaVersion21_choosesJdk21() throws IOException {
        File dir = Maven.createSpringBoot(tmp.newFolder("projetos"), "Web");
        File pom = new File(dir, "pom.xml");
        Projects.writeText(pom, Projects.readText(pom).replace(
                "<java.version>17</java.version>", "<java.version>21</java.version>"));
        String cmd = Runner.buildCommand(dir, "/root/projetos/Web", Runner.find(dir, null), 256, null);
        assertTrue(cmd.contains("apk add --no-progress maven openjdk21-jdk"));
        assertTrue(cmd.contains("[ -x /usr/lib/jvm/java-21-openjdk/bin/javac ]"));
        assertTrue(cmd.contains("export JAVA_HOME=/usr/lib/jvm/java-21-openjdk"));
        assertTrue(cmd.contains("> Usando o JDK 21"));
        assertFalse(cmd.contains("java-17-openjdk"));
    }

    @Test
    public void javaVersionInParentPom_isConsidered() throws IOException {
        File repo = tmp.newFolder("repo");
        touch(repo, "pom.xml", "<project><modules><module>web</module></modules>"
                + "<properties><java.version>25</java.version></properties></project>");
        touch(repo, "web/pom.xml", "<project/>");
        touch(repo, "web/src/main/java/A.java", "public class A { public static void main(String[] a) {} }");
        String cmd = Runner.buildCommand(repo, "/root/projetos/repo", Runner.find(repo, null), 256, null);
        assertTrue(cmd.contains("openjdk25-jdk"));
        assertTrue(cmd.contains("export JAVA_HOME=/usr/lib/jvm/java-25-openjdk"));
    }

    @Test
    public void javaVersionTooNew_failsWithClearMessage() throws IOException {
        File dir = Maven.create(tmp.newFolder("projetos"), "P");
        File pom = new File(dir, "pom.xml");
        Projects.writeText(pom, Projects.readText(pom).replace(
                "<maven.compiler.release>17<", "<maven.compiler.release>30<"));
        String cmd = Runner.buildCommand(dir, "/root/projetos/P", Runner.find(dir, null), 256, null);
        assertTrue(cmd.contains("exige o Java 30"));
        assertTrue(cmd.endsWith("; exit 1"));
        assertFalse(cmd.contains("mvn"));
    }

    @Test
    public void mavenErrorsAreCounted() {
        String out = "[ERROR] Failed to execute goal x:compile (default-compile) on project p: Compilation failure\n"
                + "[ERROR] /root/projetos/p/src/main/java/a/B.java:[11,16] cannot find symbol\n"
                + "[ERROR]   symbol:   variable x\n"
                + "[ERROR] /root/projetos/p/src/main/java/a/C.java:[3,1] ';' expected\n";
        assertEquals(2, Language.JAVA.countErrors(out));
        assertEquals(1, Language.JAVA.countErrors("A.java:3: error: oops\n"));
        assertEquals(0, Language.JAVA.countErrors("[ERROR] Failed to execute goal\n"));
    }

    @Test
    public void serverPortIn_readsSpringBootLines() {
        assertEquals(8080, Runner.serverPortIn("... Tomcat started on port 8080 (http) with context path '/'\n"));
        assertEquals(9090, Runner.serverPortIn("Tomcat started on port(s): 9090 (http) with context path ''\n"));
        assertEquals(8081, Runner.serverPortIn("Netty started on port 8081\n"));
        assertEquals(8082, Runner.serverPortIn("Jetty started on port 8082 (http/1.1) with context path '/'"));
        assertEquals(8083, Runner.serverPortIn("Undertow started on port 8083 (http)"));
        assertEquals(0, Runner.serverPortIn("Servidor iniciado"));
        assertEquals(0, Runner.serverPortIn(""));
        // número cortado no fim do pedaço: ainda não vale
        assertEquals(0, Runner.serverPortIn("Tomcat started on port 80"));
        assertEquals(0, Runner.serverPortIn("Tomcat started on port 99999 (http)"));
        assertEquals("http://127.0.0.1:8080/", Runner.serverUrl(8080));
    }
}
