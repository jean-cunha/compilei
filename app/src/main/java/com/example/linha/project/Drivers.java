package com.example.linha.project;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** Baixa o driver JDBC do banco para a pasta lib/ do projeto. Sem Android, para testar. */
public final class Drivers {

    private static final String BASE = "https://repo1.maven.org/maven2/";

    /** Versões conferidas; atualizar depois de testar. */
    public enum Driver {
        MARIADB("org/mariadb/jdbc/mariadb-java-client/3.5.1/mariadb-java-client-3.5.1.jar"),
        SQLITE("org/xerial/sqlite-jdbc/3.46.1.3/sqlite-jdbc-3.46.1.3.jar");

        final String path;

        Driver(String path) {
            this.path = path;
        }
    }

    private Drivers() {
    }

    public static String url(Driver d) {
        return BASE + d.path;
    }

    public static String fileName(Driver d) {
        return d.path.substring(d.path.lastIndexOf('/') + 1);
    }

    /**
     * Baixa o .jar para {@code lib/} e confere o SHA-1. Se o arquivo já existe,
     * não baixa de novo. Bloqueia: chame fora da thread principal.
     */
    public static File download(File project, Driver d) throws IOException {
        File lib = new File(project, "lib");
        if (!lib.isDirectory() && !lib.mkdirs()) {
            throw new IOException("Não consegui criar a pasta lib.");
        }
        File jar = new File(lib, fileName(d));
        if (jar.isFile() && jar.length() > 0) {
            return jar;
        }
        File part = new File(lib, fileName(d) + ".part");
        try {
            fetch(url(d), part);
            String expected = new String(readAll(url(d) + ".sha1"), StandardCharsets.UTF_8)
                    .trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
            String actual = sha1Hex(part);
            if (!expected.equals(actual)) {
                throw new IOException("O arquivo baixado está corrompido (SHA-1 diferente).");
            }
            if (!part.renameTo(jar)) {
                throw new IOException("Não consegui salvar " + jar.getName());
            }
        } finally {
            if (part.exists() && !part.delete()) {
                part.deleteOnExit();
            }
        }
        return jar;
    }

    private static HttpURLConnection open(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(30_000);
        c.setInstanceFollowRedirects(true);
        if (c.getResponseCode() != 200) {
            int code = c.getResponseCode();
            c.disconnect();
            throw new IOException("Falha ao baixar (" + code + "): " + address);
        }
        return c;
    }

    private static void fetch(String address, File to) throws IOException {
        HttpURLConnection c = open(address);
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        } finally {
            c.disconnect();
        }
    }

    private static byte[] readAll(String address) throws IOException {
        HttpURLConnection c = open(address);
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    public static String sha1Hex(File file) throws IOException {
        MessageDigest md;
        try {
            md = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                md.update(buf, 0, n);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) {
            sb.append(String.format(Locale.ROOT, "%02x", b));
        }
        return sb.toString();
    }
}
