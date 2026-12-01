package com.example.linha.ui;

import com.example.linha.project.Language;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Map;

/**
 * Resumo de um projeto para a lista: linguagem predominante, número de
 * arquivos, última alteração e ramo do Git. O cálculo toca o disco, então
 * roda fora da thread principal; o resto é puro e tem teste na JVM.
 */
public final class ProjectInfo {

    /** Para de contar aqui, para não demorar em projetos enormes. */
    static final int MAX_FILES = 2000;

    public final Language language;
    public final int files;
    /** O limite foi atingido: há mais arquivos do que {@link #files}. */
    public final boolean truncated;
    public final long lastModified;
    /** Ramo (ou hash curto) se houver .git; senão {@code null}. */
    public final String branch;

    ProjectInfo(Language language, int files, boolean truncated, long lastModified, String branch) {
        this.language = language;
        this.files = files;
        this.truncated = truncated;
        this.lastModified = lastModified;
        this.branch = branch;
    }

    /** Percorre o projeto (em largura), pulando .git, build e node_modules. */
    public static ProjectInfo scan(File dir) {
        Map<Language, Integer> counts = new EnumMap<>(Language.class);
        int files = 0;
        boolean truncated = false;
        long newest = dir.lastModified();
        Deque<File> queue = new ArrayDeque<>();
        queue.add(dir);
        outer:
        while (!queue.isEmpty()) {
            File[] children = queue.poll().listFiles();
            if (children == null) {
                continue;
            }
            for (File f : children) {
                if (f.isDirectory()) {
                    if (!isSkipped(f.getName())) {
                        queue.add(f);
                    }
                    continue;
                }
                if (files >= MAX_FILES) {
                    truncated = true;
                    break outer;
                }
                files++;
                newest = Math.max(newest, f.lastModified());
                Language l = Language.forFileName(f.getName());
                if (l != null) {
                    counts.merge(l, 1, Integer::sum);
                }
            }
        }
        return new ProjectInfo(predominant(counts), files, truncated, newest, readBranch(dir));
    }

    static boolean isSkipped(String dirName) {
        return dirName.equals(".git") || dirName.equals("build") || dirName.equals("node_modules");
    }

    /** Linguagem com mais arquivos; empate vale a primeira na ordem do enum; sem nenhuma, null. */
    static Language predominant(Map<Language, Integer> counts) {
        Language best = null;
        int bestCount = 0;
        for (Language l : Language.values()) {
            Integer c = counts.get(l);
            if (c != null && c > bestCount) {
                best = l;
                bestCount = c;
            }
        }
        return best;
    }

    static String readBranch(File projectDir) {
        File head = new File(projectDir, ".git/HEAD");
        if (!head.isFile()) {
            return null;
        }
        try {
            return branchFromHead(new String(Files.readAllBytes(head.toPath()), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return null;
        }
    }

    /** "ref: refs/heads/main" vira "main"; um hash solto (HEAD destacado) vira os 7 primeiros dígitos. */
    static String branchFromHead(String head) {
        String t = head == null ? "" : head.trim();
        if (t.isEmpty()) {
            return null;
        }
        String prefix = "ref: refs/heads/";
        if (t.startsWith(prefix)) {
            return t.substring(prefix.length());
        }
        if (t.startsWith("ref: ")) {
            return t.substring(t.lastIndexOf('/') + 1);
        }
        return t.length() > 7 ? t.substring(0, 7) : t;
    }

    /** "agora", "há 5 min", "há 2 h", "há 3 dias", "há 2 meses", "há 1 ano". */
    static String ago(long nowMs, long thenMs) {
        long sec = Math.max(0, (nowMs - thenMs) / 1000);
        if (sec < 60) {
            return "agora";
        }
        long min = sec / 60;
        if (min < 60) {
            return "há " + min + " min";
        }
        long h = min / 60;
        if (h < 24) {
            return "há " + h + " h";
        }
        long days = h / 24;
        if (days < 30) {
            return "há " + days + (days == 1 ? " dia" : " dias");
        }
        long months = days / 30;
        if (months < 12) {
            return "há " + months + (months == 1 ? " mês" : " meses");
        }
        long years = months / 12;
        return "há " + years + (years == 1 ? " ano" : " anos");
    }

    /** Linha de detalhes: "Python · 4 arquivos · há 2 h". */
    public String describe(long nowMs) {
        String lang = language != null ? language.label : "Projeto";
        String count = truncated ? files + "+ arquivos"
                : files == 1 ? "1 arquivo" : files + " arquivos";
        return lang + " · " + count + " · " + ago(nowMs, lastModified);
    }

    /** Sigla do selo: "JV", "PY", ...; sem linguagem, a inicial do nome. */
    public static String badgeText(Language language, String projectName) {
        if (language == null) {
            String n = projectName == null ? "" : projectName.trim();
            return n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase();
        }
        switch (language) {
            case JAVA:
                return "JV";
            case PYTHON:
                return "PY";
            case C:
                return "C";
            case CPP:
                return "C++";
            case JAVASCRIPT:
                return "JS";
            case GO:
                return "GO";
            case LUA:
                return "LUA";
            case SHELL:
                return "SH";
            default:
                return "WEB";
        }
    }

    /** Cores do selo {fundo, texto}; são cores de marca de cada linguagem, iguais nos três temas. */
    public static int[] badgeColors(Language language) {
        if (language == null) {
            return new int[]{0xFF4B5563, 0xFFFFFFFF};
        }
        switch (language) {
            case JAVA:
                return new int[]{0xFFE5484D, 0xFFFFFFFF};
            case PYTHON:
                return new int[]{0xFF3776AB, 0xFFFFD43B};
            case C:
                return new int[]{0xFF5C6BC0, 0xFFFFFFFF};
            case CPP:
                return new int[]{0xFF00599C, 0xFFFFFFFF};
            case JAVASCRIPT:
                return new int[]{0xFFF7DF1E, 0xFF1A1A1A};
            case GO:
                return new int[]{0xFF00ADD8, 0xFF062B33};
            case LUA:
                return new int[]{0xFF1E2A78, 0xFFFFFFFF};
            case SHELL:
                return new int[]{0xFF6B7280, 0xFFFFFFFF};
            default:
                return new int[]{0xFFE44D26, 0xFFFFFFFF};
        }
    }
}
