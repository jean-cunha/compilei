package com.example.linha.linux;

import android.system.ErrnoException;
import android.system.Os;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * Extrai um {@code .tar.gz} preservando links simbólicos e permissões, que é o
 * que um sistema de arquivos Linux precisa para funcionar.
 */
final class TarGzExtractor {

    private TarGzExtractor() {
    }

    /** @return quantidade de itens extraídos */
    static int extract(File archive, File destDir) throws IOException {
        if (!destDir.isDirectory() && !destDir.mkdirs()) {
            throw new IOException("Não consegui criar " + destDir);
        }
        String destPath = destDir.getAbsolutePath();
        // Hard links são resolvidos no fim, quando o arquivo de origem já existe.
        List<String[]> hardLinks = new ArrayList<>();
        int count = 0;

        try (InputStream fin = new BufferedInputStream(new FileInputStream(archive), 64 * 1024);
             TarArchiveInputStream tar = new TarArchiveInputStream(new GZIPInputStream(fin))) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextEntry()) != null) {
                File target = safeTarget(destDir, destPath, entry.getName());
                // O dono sempre pode ler e escrever: o proot finge ser root, mas
                // as permissões reais do Android continuam valendo.
                int mode = entry.getMode() & 07777;

                if (entry.isDirectory()) {
                    mkdirs(target);
                    chmod(target, mode | 0700);
                } else if (entry.isSymbolicLink()) {
                    mkdirs(target.getParentFile());
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                    try {
                        Os.symlink(entry.getLinkName(), target.getAbsolutePath());
                    } catch (ErrnoException e) {
                        throw new IOException("symlink " + entry.getName() + ": " + e.getMessage(), e);
                    }
                } else if (entry.isLink()) {
                    hardLinks.add(new String[]{entry.getName(), entry.getLinkName()});
                } else if (entry.isFile()) {
                    mkdirs(target.getParentFile());
                    try (OutputStream os = new FileOutputStream(target)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = tar.read(buf)) != -1) {
                            os.write(buf, 0, n);
                        }
                    }
                    chmod(target, mode | 0600);
                } else {
                    continue; // dispositivos, fifos: o proot usa os do Android
                }
                count++;
            }
        }

        // O Android proíbe hard links na pasta do app, então vira cópia.
        for (String[] link : hardLinks) {
            File target = safeTarget(destDir, destPath, link[0]);
            File source = safeTarget(destDir, destPath, link[1]);
            mkdirs(target.getParentFile());
            copy(source, target);
            chmod(target, 0755);
            count++;
        }
        return count;
    }

    /** Impede que um item do arquivo escape da pasta de destino com "../". */
    private static File safeTarget(File destDir, String destPath, String name) throws IOException {
        // Checagem só pelo texto do caminho: links simbólicos do Alpine apontam
        // para "/usr/..." e não podem ser resolvidos do lado do Android.
        java.nio.file.Path base = destDir.toPath().toAbsolutePath().normalize();
        java.nio.file.Path target = base.resolve(name).normalize();
        if (!target.startsWith(base)) {
            throw new IOException("Caminho inválido no arquivo: " + name);
        }
        return target.toFile();
    }

    private static void mkdirs(File dir) throws IOException {
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Não consegui criar " + dir);
        }
    }

    private static void chmod(File file, int mode) throws IOException {
        try {
            Os.chmod(file.getAbsolutePath(), mode);
        } catch (ErrnoException e) {
            throw new IOException("chmod " + file + ": " + e.getMessage(), e);
        }
    }

    private static void copy(File from, File to) throws IOException {
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        }
    }
}
