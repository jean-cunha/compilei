package com.example.linha.linux;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.FileObserver;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Abre no navegador do Android os links que programas do Linux pedem
 * (xdg-open, $BROWSER). O script grava a URL em /root/.compilei/abrir e este
 * observador lê o arquivo e dispara o ACTION_VIEW.
 */
public final class LinkOpener {

    /** Pasta e arquivo de pedidos, dentro do Linux. */
    static final String DIR_IN_LINUX = "/root/.compilei";
    static final String FILE_NAME = "abrir";

    /** Nomes dos comandos que viram o mesmo script. */
    static final String[] COMMANDS = {"xdg-open", "open", "sensible-browser", "www-browser"};

    private static final LinkOpener INSTANCE = new LinkOpener();

    private FileObserver observer;
    private File watchedDir;

    private LinkOpener() {
    }

    public static LinkOpener get() {
        return INSTANCE;
    }

    /** Conteúdo dos scripts em /usr/local/bin. "$1" sempre entre aspas. */
    static String script() {
        return "#!/bin/sh\n"
                + "# Compilei: pede ao Android para abrir o link.\n"
                + "url=\"$1\"\n"
                + "[ -n \"$url\" ] || exit 0\n"
                + "mkdir -p " + DIR_IN_LINUX + "\n"
                + "printf '%s\\n' \"$url\" >> " + DIR_IN_LINUX + "/" + FILE_NAME + "\n"
                + "exit 0\n";
    }

    /** Só linhas http/https sem espaço; o resto é ignorado. */
    static List<String> parse(String content) {
        List<String> urls = new ArrayList<>();
        if (content == null) {
            return urls;
        }
        for (String line : content.split("\n")) {
            String u = line.trim();
            String lower = u.toLowerCase(java.util.Locale.ROOT);
            if ((lower.startsWith("http://") || lower.startsWith("https://"))
                    && u.length() > 8 && !u.matches(".*[\\s\u0000-\u001f].*")
                    && !urls.contains(u)) {
                urls.add(u);
            }
        }
        return urls;
    }

    /** Grava os scripts (se mudaram) e garante o observador. Seguro de repetir. */
    public synchronized void ensure(Context context, File rootfs) throws IOException {
        File bin = new File(rootfs, "usr/local/bin");
        if (!bin.isDirectory() && !bin.mkdirs()) {
            throw new IOException("Não consegui criar " + bin);
        }
        byte[] want = script().getBytes(StandardCharsets.UTF_8);
        for (String name : COMMANDS) {
            File f = new File(bin, name);
            if (!f.isFile() || !java.util.Arrays.equals(Files.readAllBytes(f.toPath()), want)) {
                Files.write(f.toPath(), want);
            }
            //noinspection ResultOfMethodCallIgnored
            f.setExecutable(true, false);
        }
        File dir = new File(rootfs, DIR_IN_LINUX.substring(1));
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Não consegui criar " + dir);
        }
        Context app = context.getApplicationContext();
        if (observer != null) {
            observer.stopWatching(); // a pasta pode ter sido recriada (reinstalação)
        }
        watchedDir = dir;
        observer = new FileObserver(dir.getAbsolutePath(),
                FileObserver.CLOSE_WRITE | FileObserver.MODIFY | FileObserver.CREATE
                        | FileObserver.MOVED_TO) {
            @Override
            public void onEvent(int event, String path) {
                if (FILE_NAME.equals(path)) {
                    drain(app);
                }
            }
        };
        observer.startWatching();
        drain(app); // pedido que ficou de antes
    }

    private synchronized void drain(Context app) {
        File dir = watchedDir;
        if (dir == null) {
            return;
        }
        File req = new File(dir, FILE_NAME);
        if (!req.isFile()) {
            return;
        }
        // Renomear é atômico: o script que gravar depois cria um arquivo novo.
        File taken = new File(dir, FILE_NAME + ".lido");
        if (!req.renameTo(taken)) {
            return;
        }
        try {
            String text = new String(Files.readAllBytes(taken.toPath()), StandardCharsets.UTF_8);
            for (String url : parse(text)) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    app.startActivity(i);
                } catch (RuntimeException ignored) {
                    // sem navegador ou bloqueado em segundo plano
                }
            }
        } catch (IOException ignored) {
            // sem leitura, sem link
        } finally {
            //noinspection ResultOfMethodCallIgnored
            taken.delete();
        }
    }
}
