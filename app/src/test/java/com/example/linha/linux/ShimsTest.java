package com.example.linha.linux;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

public class ShimsTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void translate_knownNames() {
        assertEquals("python3-tkinter", Shims.translate("python3-tk"));
        assertEquals("py3-pip", Shims.translate("python3-pip"));
        assertEquals("python3", Shims.translate("python3-venv"));
        assertEquals("build-base", Shims.translate("build-essential"));
        assertEquals("pkgconf", Shims.translate("pkg-config"));
        assertEquals("gtk+3.0-dev", Shims.translate("libgtk-3-dev"));
        assertEquals("sdl2-dev", Shims.translate("libsdl2-dev"));
        assertEquals("freeglut-dev", Shims.translate("freeglut3-dev"));
        assertEquals("openjdk21", Shims.translate("default-jdk"));
        assertEquals("openjdk21", Shims.translate("openjdk-17-jdk"));
        assertEquals("go", Shims.translate("golang-go"));
        assertEquals("mariadb mariadb-client", Shims.translate("mysql-server"));
        assertEquals("mariadb-client", Shims.translate("mysql-client"));
        assertEquals("sqlite", Shims.translate("sqlite3"));
        assertEquals("iputils", Shims.translate("iputils-ping"));
        assertEquals("bind-tools", Shims.translate("dnsutils"));
        assertEquals("py3-pygame", Shims.translate("python3-pygame"));
    }

    @Test
    public void translate_unknownKeepsName() {
        assertEquals("ripgrep", Shims.translate("ripgrep"));
    }

    @Test
    public void aptScript_hasEveryTranslationAndCommand() {
        String s = Shims.aptScript();
        for (java.util.Map.Entry<String, String> e : Shims.table().entrySet()) {
            assertTrue(e.getKey(), s.contains(e.getKey() + ") echo '" + e.getValue() + "';;"));
        }
        for (String c : new String[]{"update)", "upgrade|full-upgrade|dist-upgrade)", "install)",
                "remove|purge)", "search)", "show)", "list)"}) {
            assertTrue(c, s.contains(c));
        }
        assertTrue(s.contains("apk add $nomes"));
        assertTrue(s.contains("apk del $nomes"));
        assertTrue(s.contains("apk info -a"));
        assertTrue(s.contains("> Este Linux é Alpine: usando"));
        assertTrue(s.contains("não existe no Alpine. Procure com: apk search"));
        assertTrue(s.startsWith("#!/bin/sh\n"));
    }

    @Test
    public void sudoScript_handlesOptionsAndLogin() {
        String s = Shims.sudoScript();
        assertTrue(s.startsWith("#!/bin/sh\n"));
        assertTrue(s.contains("-u|-g"));
        assertTrue(s.contains("-E") && s.contains("-H") && s.contains("-S"));
        assertTrue(s.contains("exec sh -l"));
        assertTrue(s.contains("exec \"$@\""));
        assertTrue(s.contains("Uso: sudo"));
    }

    @Test
    public void ensure_writesExecutableScriptsOnce() throws IOException {
        File root = tmp.newFolder("rootfs");
        Shims.ensure(root);
        File bin = new File(root, "usr/local/bin");
        for (String n : new String[]{"sudo", "apt", "apt-get"}) {
            File f = new File(bin, n);
            assertTrue(n, f.isFile() && f.canExecute());
        }
        File sudo = new File(bin, "sudo");
        long when = 1_000_000_000L;
        assertTrue(sudo.setLastModified(when));
        Shims.ensure(root);
        assertEquals("não regrava se igual", when, sudo.lastModified());
        Files.write(sudo.toPath(), "velho".getBytes());
        Shims.ensure(root);
        assertEquals(Shims.sudoScript(), new String(Files.readAllBytes(sudo.toPath())));
    }
}
