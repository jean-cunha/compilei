package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LanguageTest {

    @Test
    public void forFileName_knowsExtensionsIgnoringCase() {
        assertEquals(Language.PYTHON, Language.forFileName("x.py"));
        assertEquals(Language.PYTHON, Language.forFileName("MAIN.PY"));
        assertEquals(Language.C, Language.forFileName("util.h"));
        assertEquals(Language.CPP, Language.forFileName("util.hpp"));
        assertEquals(Language.JAVASCRIPT, Language.forFileName("a.mjs"));
        assertNull(Language.forFileName("notas.txt"));
        assertNull(Language.forFileName("Makefile"));
    }

    @Test
    public void forRunnableFile_skipsHeaders() {
        assertNull(Language.forRunnableFile("x.h"));
        assertNull(Language.forRunnableFile("x.hpp"));
        assertEquals(Language.C, Language.forRunnableFile("x.c"));
        assertEquals(Language.SHELL, Language.forRunnableFile("run.sh"));
    }

    @Test
    public void installSnippet_python_installsWithRetryAfterUpdate() {
        String s = Language.PYTHON.installSnippet();
        assertTrue(s.contains("apk add --no-progress python3"));
        assertTrue(s.contains("> Instalando Python (só na primeira vez)..."));
        assertTrue(s.contains("apk update"));
        assertTrue(s.contains("apk fix --no-progress python3"));
        assertTrue(s.contains("cat /tmp/apk-python.log; exit 1"));
        assertTrue(Language.C.installSnippet().contains("gcc --version"));
        assertTrue(Language.CPP.installSnippet().contains("g++ --version"));
        assertTrue(Language.JAVASCRIPT.template().contains("process.stdin.destroy();"));
        assertEquals("", Language.SHELL.installSnippet());
        assertEquals("", Language.JAVA.installSnippet());
    }

    @Test
    public void countErrors_c() {
        String gcc = "main.c: In function 'main':\n"
                + "main.c:5:5: error: expected ';' before 'return'\n"
                + "util.c:3:1: fatal error: nada.h: No such file or directory\n";
        assertEquals(2, Language.C.countErrors(gcc));
        String link = "/usr/bin/ld: /tmp/x.o: in function `main':\n"
                + "main.c:(.text+0x5): undefined reference to `soma'\n";
        assertEquals(1, Language.C.countErrors(link));
        assertEquals(0, Language.CPP.countErrors("> Executando main.cpp\nOlá\n"));
    }

    @Test
    public void countErrors_python() {
        String trace = "Traceback (most recent call last):\n"
                + "  File \"main.py\", line 3, in <module>\n"
                + "    print(1/0)\n"
                + "ZeroDivisionError: division by zero\n";
        assertEquals(1, Language.PYTHON.countErrors(trace));
        String syntax = "  File \"main.py\", line 1\n"
                + "    print(\"a\"\n"
                + "         ^\n"
                + "SyntaxError: '(' was never closed\n";
        assertEquals(1, Language.PYTHON.countErrors(syntax));
    }

    @Test
    public void countErrors_node() {
        String out = "/root/projetos/P/index.js:1\n"
                + "console.log(x);\n"
                + "ReferenceError: x is not defined\n"
                + "    at Object.<anonymous> (/root/projetos/P/index.js:1:13)\n"
                + "    at Module._compile (node:internal/modules/cjs/loader:1)\n";
        assertEquals(1, Language.JAVASCRIPT.countErrors(out));
    }

    @Test
    public void countErrors_go() {
        String out = "# command-line-arguments\n"
                + "./main.go:5:2: undefined: x\n"
                + "./main.go:6:2: undefined: y\n"
                + "panic: runtime error: index out of range\n";
        assertEquals(3, Language.GO.countErrors(out));
        assertEquals(2, Language.GO.countErrors("./main.go:5:2: a\n./main.go:6:2: b\n"));
        assertEquals(1, Language.GO.countErrors("panic: boom\n"));
    }

    @Test
    public void countErrors_luaShellJava() {
        assertEquals(1, Language.LUA.countErrors(
                "lua5.4: main.lua:2: attempt to call a nil value\nstack traceback:\n"));
        assertEquals(1, Language.SHELL.countErrors("main.sh: line 3: foo: not found\n"));
        String javac = "> Compilando...\n"
                + "src/Main.java:3: error: ';' expected\n"
                + "    int x = 1\n"
                + "src/util/Calc.java:10: error: cannot find symbol\n"
                + "2 errors\n";
        assertEquals(2, Language.JAVA.countErrors(javac));
        assertEquals(0, Language.JAVA.countErrors("> Executando Main\nOlá\n"));
    }

    @Test
    public void countErrors_noFalsePositivesOnPlainText() {
        String text = "Erro: valor inválido\nError: x\n";
        for (Language l : Language.values()) {
            assertEquals(l.name(), 0, l.countErrors(text));
        }
    }

    @Test
    public void hasMain_ignoresComments() {
        assertTrue(Language.C.hasMain("int main(void) { return 0; }"));
        assertTrue(Language.GO.hasMain("package main\n\nfunc main() {\n}\n"));
        assertTrue(Language.JAVA.hasMain("class A { public static void main(String[] a) {} }"));
        assertFalse(Language.JAVA.hasMain("// static void main(\nclass A {}"));
        assertFalse(Language.C.hasMain("/* int main() */ int soma(int a) { return a; }"));
        assertTrue(Language.PYTHON.hasMain("print(1)"));
    }

    @Test
    public void entryFileNamesAndTemplates_areConsistent() {
        for (Language l : Language.values()) {
            assertEquals(l, Language.forRunnableFile(l.entryFileName()));
            assertFalse(l.template().isEmpty());
        }
    }

    @Test
    public void web_isRecognizedButNotRunnableByCss() {
        assertEquals(Language.WEB, Language.forFileName("a.css"));
        assertNull(Language.forRunnableFile("a.css"));
        assertEquals(Language.WEB, Language.forRunnableFile("index.html"));
        assertTrue(Language.WEB.installSnippet().contains("busybox-extras"));
        assertFalse(Language.WEB.needsMain());
        assertFalse(Language.WEB.compiles());
        assertEquals(0, Language.WEB.countErrors("Error: x\n"));
        assertEquals(2, Language.WEB.extraFiles().length);
        assertEquals(0, Language.JAVA.extraFiles().length);
        assertTrue(Language.WEB.template().contains("<html lang=\"pt-BR\">"));
    }
}
