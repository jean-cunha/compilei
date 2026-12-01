package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class DriversTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void urls_pointToMavenCentralJars() {
        for (Drivers.Driver d : Drivers.Driver.values()) {
            assertTrue(Drivers.url(d).startsWith("https://repo1.maven.org/maven2/"));
            assertTrue(Drivers.url(d).endsWith(".jar"));
        }
    }

    @Test
    public void fileName_isLastPathPart() {
        assertEquals("mariadb-java-client-3.5.1.jar", Drivers.fileName(Drivers.Driver.MARIADB));
        assertEquals("sqlite-jdbc-3.46.1.3.jar", Drivers.fileName(Drivers.Driver.SQLITE));
    }

    @Test
    public void sha1Hex_ofAbc() throws Exception {
        File f = tmp.newFile("abc.txt");
        Files.write(f.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", Drivers.sha1Hex(f));
    }
}
