package com.example.linha.project;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Abas abertas de um projeto, guardadas como texto para voltarem na próxima
 * vez (decisão 028). Sem dependência do Android.
 */
public final class OpenTabs {

    private static final String VERSION = "v1";

    /** Abas lidas do texto guardado. */
    public static final class Saved {
        public final List<String> paths;
        public final int current;

        public Saved(List<String> paths, int current) {
            this.paths = paths;
            this.current = current;
        }
    }

    private OpenTabs() {
    }

    /** {@code "v1\n<atual>\n<rel>\n<rel>…"}; caminho com quebra de linha é pulado. */
    public static String encode(List<String> relPaths, int current) {
        List<String> ok = new ArrayList<>();
        int newCurrent = -1;
        for (int i = 0; i < relPaths.size(); i++) {
            String p = relPaths.get(i);
            if (p == null || p.isEmpty() || p.indexOf('\n') >= 0 || p.indexOf('\r') >= 0) {
                continue;
            }
            if (i == current) {
                newCurrent = ok.size();
            }
            ok.add(p);
        }
        StringBuilder sb = new StringBuilder(VERSION).append('\n').append(newCurrent);
        for (String p : ok) {
            sb.append('\n').append(p);
        }
        return sb.toString();
    }

    /** Lixo ou texto vazio dá lista vazia e {@code current = -1}. */
    public static Saved decode(String s) {
        List<String> paths = new ArrayList<>();
        if (s == null) {
            return new Saved(paths, -1);
        }
        String[] lines = s.split("\n", -1);
        if (lines.length < 2 || !VERSION.equals(lines[0])) {
            return new Saved(paths, -1);
        }
        int current;
        try {
            current = Integer.parseInt(lines[1].trim());
        } catch (NumberFormatException e) {
            return new Saved(paths, -1);
        }
        for (int i = 2; i < lines.length; i++) {
            if (!lines[i].isEmpty()) {
                paths.add(lines[i]);
            }
        }
        if (current < 0 || current >= paths.size()) {
            current = paths.isEmpty() ? -1 : paths.size() - 1;
        }
        return new Saved(paths, current);
    }

    /** Caminho relativo à raiz do projeto, com {@code /}. */
    public static String relative(File project, File f) {
        return project.toPath().relativize(f.toPath()).toString().replace(File.separatorChar, '/');
    }

    /** O arquivo do caminho relativo, ou {@code null} se sair do projeto. */
    public static File resolve(File project, String rel) {
        if (rel == null || rel.isEmpty() || rel.startsWith("/")) {
            return null;
        }
        File f = new File(project, rel);
        return ProjectTree.isInside(project, f) ? f : null;
    }
}
