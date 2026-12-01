package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;

public class GuiTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void python_detectsTkinterAndTurtle() {
        assertEquals(Gui.Kit.TKINTER, Gui.detect(Language.PYTHON, "import tkinter as tk\n"));
        assertEquals(Gui.Kit.TKINTER, Gui.detect(Language.PYTHON, "from tkinter import *\n"));
        assertEquals(Gui.Kit.TKINTER, Gui.detect(Language.PYTHON, "import turtle\n"));
        assertEquals(Gui.Kit.TKINTER, Gui.detect(Language.PYTHON, "import os, tkinter\n"));
        assertEquals(Gui.Kit.TKINTER, Gui.detect(Language.PYTHON, "try:\n    import Tkinter\nexcept: pass\n"));
    }

    @Test
    public void python_detectsPygame() {
        assertEquals(Gui.Kit.PYGAME, Gui.detect(Language.PYTHON, "import pygame\n"));
        assertEquals(Gui.Kit.PYGAME, Gui.detect(Language.PYTHON, "import pygame as pg\n"));
        assertEquals(Gui.Kit.PYGAME, Gui.detect(Language.PYTHON, "from pygame import mixer\n"));
    }

    @Test
    public void python_ignoresCommentsAndLookalikes() {
        assertNull(Gui.detect(Language.PYTHON, "# import tkinter\nprint('oi')\n"));
        assertNull(Gui.detect(Language.PYTHON, "import mytkinter\n"));
        assertNull(Gui.detect(Language.PYTHON, "print('tkinter')\n"));
        assertNull(Gui.detect(Language.PYTHON, "import pygame_menu_fake_x\n"));
    }

    @Test
    public void c_detectsKits() {
        assertEquals(Gui.Kit.GTK3, Gui.detect(Language.C, "#include <gtk/gtk.h>\nint main(){}"));
        assertEquals(Gui.Kit.SDL2, Gui.detect(Language.C, "#include <SDL2/SDL.h>\n"));
        assertEquals(Gui.Kit.SDL2, Gui.detect(Language.CPP, "#include <SDL.h>\n"));
        assertEquals(Gui.Kit.SDL2, Gui.detect(Language.C, "# include \"SDL2/SDL_image.h\"\n"));
        assertEquals(Gui.Kit.GLUT, Gui.detect(Language.C, "#include <GL/glut.h>\n"));
        assertEquals(Gui.Kit.GLUT, Gui.detect(Language.CPP, "#include <GL/freeglut.h>\n"));
    }

    @Test
    public void c_ignoresCommentsAndPlainCode() {
        assertNull(Gui.detect(Language.C, "// #include <SDL2/SDL.h>\n#include <stdio.h>\n"));
        assertNull(Gui.detect(Language.C, "/*\n#include <gtk/gtk.h>\n*/\nint main(){return 0;}\n"));
        assertNull(Gui.detect(Language.C, "#include <stdio.h>\nint main(){puts(\"SDL.h\");}\n"));
        assertNull(Gui.detect(Language.C, "#include <GL/gl.h>\n"));
    }

    @Test
    public void lua_detectsLove() {
        assertEquals(Gui.Kit.LOVE, Gui.detect(Language.LUA, "function love.load()\nend\n"));
        assertEquals(Gui.Kit.LOVE, Gui.detect(Language.LUA, "love.graphics.print('a',1,1)\n"));
        assertNull(Gui.detect(Language.LUA, "-- function love.load()\nprint('oi')\n"));
        assertNull(Gui.detect(Language.LUA, "--[[ love.draw ]]\nprint('oi')\n"));
        assertNull(Gui.detect(Language.LUA, "local glove = 1\nprint(glove.update)\n"));
    }

    @Test
    public void java_swingAndAwt() {
        assertEquals(Gui.Kit.JAVA_SWING, Gui.detect(Language.JAVA, "import javax.swing.*;\n"));
        assertEquals(Gui.Kit.JAVA_SWING, Gui.detect(Language.JAVA, "import java.awt.Color;\n"));
        assertNull(Gui.detect(Language.JAVA, "// import javax.swing.*;\nclass A {}\n"));
    }

    @Test
    public void otherLanguagesNeverHaveGui() {
        assertNull(Gui.detect(Language.GO, "import tkinter"));
        assertNull(Gui.detect(Language.SHELL, "#include <SDL2/SDL.h>"));
        assertNull(Gui.detect(null, "import tkinter"));
        assertNull(Gui.detect(Language.PYTHON, null));
    }

    @Test
    public void detectProject_looksAtAllFilesOfTheLanguage() throws IOException {
        File p = tmp.newFolder("P");
        File main = new File(p, "main.py");
        Projects.writeText(main, "import jogo\njogo.rodar()\n");
        Projects.writeText(new File(p, "jogo.py"), "import pygame\n");
        Runner.Target t = new Runner.Target(Language.PYTHON, main, null);
        assertEquals(Gui.Kit.PYGAME, Gui.detect(p, t));
    }

    @Test
    public void detectProject_skipsBuildAndOtherLanguages() throws IOException {
        File p = tmp.newFolder("Q");
        File main = new File(p, "main.c");
        Projects.writeText(main, "#include <stdio.h>\nint main(){return 0;}\n");
        File build = new File(p, "build");
        assertTrue(build.mkdirs());
        Projects.writeText(new File(build, "velho.c"), "#include <SDL2/SDL.h>\n");
        Projects.writeText(new File(p, "script.py"), "import tkinter\n");
        Runner.Target t = new Runner.Target(Language.C, main, null);
        assertNull(Gui.detect(p, t));
        Projects.writeText(new File(p, "janela.h"), "#include <gtk/gtk.h>\n");
        assertEquals(Gui.Kit.GTK3, Gui.detect(p, t));
    }

    @Test
    public void detectProject_javaUsesExistingRule() throws IOException {
        File p = tmp.newFolder("J");
        File src = new File(p, "src");
        assertTrue(src.mkdirs());
        File main = new File(src, "Main.java");
        Projects.writeText(main, "public class Main { public static void main(String[] a) {} }\n");
        Runner.Target t = new Runner.Target(Language.JAVA, main, "Main");
        assertNull(Gui.detect(p, t));
        Projects.writeText(main, "import javax.swing.*;\npublic class Main {}\n");
        assertEquals(Gui.Kit.JAVA_SWING, Gui.detect(p, t));
    }

    @Test
    public void setupSnippet_installsOnlyWhatIsMissing() {
        String s = Gui.setupSnippet(Gui.Kit.SDL2, Language.C);
        assertTrue(s.contains("apk info -e"));
        assertTrue(s.contains("sdl2-dev pkgconf mesa-dri-gallium"));
        assertTrue(s.contains("> Instalando SDL2 (só na primeira vez"));
        assertTrue(s.contains("/tmp/apk-gui.log"));
        assertTrue(s.contains("gcc --version"));
        assertTrue(s.contains("apk fix"));
        assertTrue(s.contains("LIBGL_ALWAYS_SOFTWARE=1 SDL_AUDIODRIVER=dummy"));
    }

    @Test
    public void setupSnippet_pythonAndSwing() {
        String s = Gui.setupSnippet(Gui.Kit.TKINTER, Language.PYTHON);
        assertTrue(s.contains("python3-tkinter"));
        assertFalse(s.contains("gcc"));
        assertFalse(s.contains("LIBGL_ALWAYS_SOFTWARE"));
        assertEquals("", Gui.setupSnippet(Gui.Kit.JAVA_SWING, Language.JAVA));
        assertEquals("", Gui.setupSnippet(null, Language.C));
    }

    @Test
    public void kitFlags() {
        assertEquals("$(pkg-config --cflags --libs gtk+-3.0)", Gui.Kit.GTK3.compileFlags);
        assertEquals("$(pkg-config --cflags --libs sdl2)", Gui.Kit.SDL2.compileFlags);
        assertEquals("-lglut -lGL -lm", Gui.Kit.GLUT.compileFlags);
        assertTrue(Gui.Kit.GTK3.packages.contains("gtk+3.0-dev pkgconf"));
        assertTrue(Gui.Kit.GLUT.packages.contains("freeglut-dev mesa-dev"));
    }

    @Test
    public void templates_areDetectedByTheirOwnKit() {
        assertEquals(5, Gui.templates().size());
        Gui.Kit[] expected = {Gui.Kit.TKINTER, Gui.Kit.PYGAME, Gui.Kit.SDL2, Gui.Kit.GTK3, Gui.Kit.LOVE};
        for (int i = 0; i < expected.length; i++) {
            Gui.Template t = Gui.templates().get(i);
            assertEquals(t.label, expected[i], Gui.detect(t.language, t.code));
            assertEquals(t.language.entryFileName(), t.fileName);
        }
    }

    @Test
    public void createWithTemplate_writesTheMainFile() throws IOException {
        Gui.Template t = Gui.templates().get(0);
        File dir = Projects.createWithTemplate(tmp.getRoot(), "Janela", t);
        assertEquals(t.code, Projects.readText(new File(dir, "main.py")));
        try {
            Projects.createWithTemplate(tmp.getRoot(), "Janela", t);
        } catch (IOException e) {
            assertTrue(e.getMessage().contains("Já existe"));
            return;
        }
        throw new AssertionError("devia recusar nome repetido");
    }

    @Test(expected = IOException.class)
    public void createWithTemplate_rejectsBadName() throws IOException {
        Projects.createWithTemplate(tmp.getRoot(), "com espaço", Gui.templates().get(0));
    }
}
