package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;

public class RunnerTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File project;

    @Before
    public void setUp() throws IOException {
        project = tmp.newFolder("P");
    }

    private File write(String path, String text) throws IOException {
        File f = new File(project, path);
        //noinspection ResultOfMethodCallIgnored
        f.getParentFile().mkdirs();
        Projects.writeText(f, text);
        return f;
    }

    private String command(Runner.Target t) throws IOException {
        return Runner.buildCommand(project, "/root/projetos/P", t, 256, null);
    }

    @Test
    public void find_prefersOpenPythonFile() throws IOException {
        write("main.py", "print(1)\n");
        File other = write("outro.py", "print(2)\n");
        Runner.Target t = Runner.find(project, other);
        assertEquals(Language.PYTHON, t.language);
        assertEquals(other, t.entry);
    }

    @Test
    public void find_ignoresOpenFileThatNoLongerExists() throws IOException {
        File main = write("main.py", "print(1)\n");
        File gone = new File(project, "apagado.py");
        Runner.Target t = Runner.find(project, gone);
        assertEquals(main, t.entry);
    }

    @Test
    public void find_txtOpenWithJavaMain_runsJava() throws IOException {
        write("src/Main.java", "public class Main { public static void main(String[] a) {} }");
        File txt = write("notas.txt", "oi");
        write("main.py", "print(1)\n");
        Runner.Target t = Runner.find(project, txt);
        assertEquals(Language.JAVA, t.language);
        assertEquals("Main", t.mainClass);
    }

    @Test
    public void find_withoutJava_findsConventionalName() throws IOException {
        File main = write("main.py", "print(1)\n");
        write("zzz.py", "print(2)\n");
        Runner.Target t = Runner.find(project, null);
        assertEquals(main, t.entry);
        assertEquals(Language.PYTHON, t.language);
    }

    @Test
    public void find_cOpenWithoutMain_usesFileWithMain() throws IOException {
        File util = write("util.c", "int soma(int a, int b) { return a + b; }\n");
        File main = write("main.c", "int main(void) { return 0; }\n");
        Runner.Target t = Runner.find(project, util);
        assertEquals(main, t.entry);
    }

    @Test
    public void find_javaOpenWithoutMain_fallsBackToPython() throws IOException {
        File java = write("src/Util.java", "public class Util {}");
        File py = write("main.py", "print(1)\n");
        Runner.Target t = Runner.find(project, java);
        assertEquals(py, t.entry);
    }

    @Test
    public void find_emptyProject_returnsNull() throws IOException {
        assertNull(Runner.find(project, null));
    }

    @Test
    public void find_lastResort_firstRunnableFile() throws IOException {
        File f = write("scripts/ola.lua", "print('oi')");
        Runner.Target t = Runner.find(project, null);
        assertNotNull(t);
        assertEquals(f, t.entry);
        assertEquals(Language.LUA, t.language);
    }

    @Test
    public void relativePath_usesSlashes() throws IOException {
        File f = write("src/a b/x.py", "");
        assertEquals("src/a b/x.py", Runner.relativePath(project, f));
    }

    @Test
    public void command_python_quotesPaths() throws IOException {
        File f = write("src/meu arquivo.py", "print(1)\n");
        String cmd = command(new Runner.Target(Language.PYTHON, f, null));
        assertTrue(cmd.contains("cd '/root/projetos/P'"));
        assertTrue(cmd.contains("exec python3 -u 'src/meu arquivo.py'"));
        assertTrue(cmd.contains("/tmp/pocketdev/P"));
        assertTrue(cmd.startsWith("if ! { command -v python3"));
        assertFalse(cmd.contains("rm -rf build"));
    }

    @Test
    public void command_c_compilesFilesWithoutMain() throws IOException {
        File main = write("main.c", "int main(void) { return 0; }\n");
        write("util.c", "int soma(int a) { return a; }\n");
        write("outro.c", "int main(void) { return 1; }\n");
        String cmd = command(new Runner.Target(Language.C, main, null));
        assertTrue(cmd.contains("'main.c'"));
        assertTrue(cmd.contains("'util.c'"));
        assertFalse(cmd.contains("outro.c"));
        assertTrue(cmd.contains("sem_buffer"));
        assertTrue(cmd.contains("-lm"));
        assertTrue(cmd.contains("gcc -o"));
        assertTrue(cmd.contains("/tmp/pocketdev/P"));
        assertFalse(cmd.contains("rm -rf build"));
    }

    @Test
    public void command_cpp_usesGppWithoutLm() throws IOException {
        File main = write("main.cpp", "int main() { return 0; }\n");
        String cmd = command(new Runner.Target(Language.CPP, main, null));
        assertTrue(cmd.contains("g++ -o"));
        assertFalse(cmd.contains("-lm"));
    }

    @Test
    public void command_go_setsEnvAndSkipsTests() throws IOException {
        File main = write("main.go", "package main\n\nfunc main() {}\n");
        write("util.go", "package main\n\nfunc soma() {}\n");
        write("x_test.go", "package main\n");
        String cmd = command(new Runner.Target(Language.GO, main, null));
        assertTrue(cmd.contains("GOFLAGS=-buildvcs=false"));
        assertTrue(cmd.contains("GOTOOLCHAIN=local"));
        assertTrue(cmd.contains("'util.go'"));
        assertFalse(cmd.contains("x_test.go"));
        assertTrue(cmd.contains("/tmp/pocketdev/P"));
        assertFalse(cmd.contains("rm -rf build"));
    }

    @Test
    public void command_luaNodeShell() throws IOException {
        File lua = write("main.lua", "print(1)");
        File js = write("index.js", "console.log(1)");
        File sh = write("main.sh", "echo 1");
        assertTrue(command(new Runner.Target(Language.LUA, lua, null))
                .contains("lua5.4 -e 'io.stdout:setvbuf(\"no\")' 'main.lua'"));
        assertTrue(command(new Runner.Target(Language.JAVASCRIPT, js, null))
                .contains("exec node 'index.js'"));
        String shCmd = command(new Runner.Target(Language.SHELL, sh, null));
        assertTrue(shCmd.contains("exec sh 'main.sh'"));
        assertFalse(shCmd.contains("rm -rf build"));
    }

    @Test
    public void command_java_usesBuildDirOutsideProject() throws IOException {
        File java = write("src/Main.java",
                "public class Main { public static void main(String[] a) {} }");
        Runner.Target t = Runner.find(project, java);
        String cmd = Runner.buildCommand(project, "/root/projetos/P", t, 192, null);
        assertTrue(cmd.contains("-Xmx192m"));
        assertTrue(cmd.contains("/tmp/pocketdev/P"));
        assertFalse(cmd.contains("rm -rf build"));
    }

    @Test
    public void buildDir_isUnderTmp() {
        assertEquals("/tmp/pocketdev/P", Runner.buildDir(project));
    }

    @Test
    public void find_openHtml_isWeb() throws IOException {
        File html = write("pagina.html", "<h1>oi</h1>");
        Runner.Target t = Runner.find(project, html);
        assertEquals(Language.WEB, t.language);
        assertEquals(html, t.entry);
    }

    @Test
    public void find_openCss_usesRootIndex() throws IOException {
        File index = write("index.html", "<h1>oi</h1>");
        File css = write("css/style.css", "body {}");
        Runner.Target t = Runner.find(project, css);
        assertEquals(Language.WEB, t.language);
        assertEquals(index, t.entry);
    }

    @Test
    public void find_openJs_isWebOnlyWithoutPackageJson() throws IOException {
        File index = write("index.html", "<script src=\"script.js\"></script>");
        File js = write("script.js", "console.log(1)");
        Runner.Target web = Runner.find(project, js);
        assertEquals(Language.WEB, web.language);
        assertEquals(index, web.entry);
        write("package.json", "{}");
        Runner.Target node = Runner.find(project, js);
        assertEquals(Language.JAVASCRIPT, node.language);
    }

    @Test
    public void find_webProjectWithoutOpenFile_isWeb() throws IOException {
        File index = write("index.html", "<h1>oi</h1>");
        write("style.css", "");
        write("script.js", "console.log(1)");
        Runner.Target t = Runner.find(project, null);
        assertEquals(Language.WEB, t.language);
        assertEquals(index, t.entry);
    }

    @Test
    public void command_web_servesWithBusyboxHttpd() throws IOException {
        File index = write("index.html", "<h1>oi</h1>");
        String cmd = command(new Runner.Target(Language.WEB, index, null));
        assertTrue(cmd.contains("busybox-extras httpd -f -v -p 127.0.0.1:8080"));
        assertTrue(cmd.contains("cd '/root/projetos/P'"));
        assertTrue(cmd.contains("-h ."));
        assertTrue(cmd.contains("exec busybox-extras"));
    }

    @Test
    public void webUrl_encodesPathParts() throws IOException {
        File index = write("index.html", "");
        assertEquals("http://127.0.0.1:8080/", Runner.webUrl(project, index));
        File other = write("pasta/minha página.html", "");
        assertEquals("http://127.0.0.1:8080/pasta/minha%20p%C3%A1gina.html",
                Runner.webUrl(project, other));
    }

    @Test
    public void buildCommand_pythonWithWindowStartsScreenAndInstallsTk() throws IOException {
        File main = write("main.py", "import tkinter\n");
        Runner.Target t = new Runner.Target(Language.PYTHON, main, null);
        String cmd = Runner.buildCommand(project, "/root/projetos/P", t, 256, "800x600");
        assertTrue(cmd.contains("python3-tkinter"));
        assertTrue(cmd.contains("Xvnc :1 -geometry 800x600"));
        assertTrue(cmd.contains("export DISPLAY=:1"));
        assertTrue(cmd.indexOf("python3-tkinter") < cmd.indexOf("Xvnc"));
        assertTrue(cmd.contains("exec python3 -u 'main.py'"));
        assertFalse(command(t).contains("Xvnc"));
    }

    @Test
    public void buildCommand_cWithSdlUsesPkgConfig() throws IOException {
        File main = write("main.c", "#include <SDL2/SDL.h>\nint main(void){return 0;}\n");
        Runner.Target t = new Runner.Target(Language.C, main, null);
        String cmd = Runner.buildCommand(project, "/root/projetos/P", t, 256, "800x600");
        assertTrue(cmd.contains("sdl2-dev"));
        assertTrue(cmd.contains("-lm $(pkg-config --cflags --libs sdl2) && "));
        assertTrue(cmd.contains("LIBGL_ALWAYS_SOFTWARE=1"));
        assertTrue(cmd.contains("Xvnc"));
    }

    @Test
    public void buildCommand_loveRunsFolderOfMainLua() throws IOException {
        File main = write("jogo/main.lua", "function love.draw() end\n");
        Runner.Target t = new Runner.Target(Language.LUA, main, null);
        String cmd = Runner.buildCommand(project, "/root/projetos/P", t, 256, "800x600");
        assertTrue(cmd.contains("cd 'jogo' && "));
        assertTrue(cmd.contains("exec love ."));
        assertTrue(cmd.contains("Xvnc"));
    }

    @Test
    public void buildCommand_plainProgramsUnchanged() throws IOException {
        File main = write("main.c", "#include <stdio.h>\nint main(void){return 0;}\n");
        String cmd = command(new Runner.Target(Language.C, main, null));
        assertFalse(cmd.contains("pkg-config"));
        assertFalse(cmd.contains("Xvnc"));
        assertFalse(cmd.contains("apk-gui"));
    }
}
