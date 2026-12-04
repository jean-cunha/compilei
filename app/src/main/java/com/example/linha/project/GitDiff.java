package com.example.linha.project;

import java.util.ArrayList;
import java.util.List;

/** Linhas de um {@code git diff}, já classificadas para colorir. Classe pura. */
public final class GitDiff {

    public enum Type { ADDED, REMOVED, HUNK, CONTEXT }

    public static final class Line {
        public final Type type;
        public final String text;

        Line(Type type, String text) {
            this.type = type;
            this.text = text;
        }
    }

    private GitDiff() {
    }

    /**
     * Classifica as linhas. O cabeçalho técnico (diff --git, index, ---, +++)
     * é descartado quando há trechos "@@"; se não houver (arquivo binário),
     * tudo é mostrado como veio.
     */
    public static List<Line> parse(List<String> lines) {
        boolean hasHunk = false;
        for (String l : lines) {
            if (l.startsWith("@@")) {
                hasHunk = true;
                break;
            }
        }
        List<Line> out = new ArrayList<>();
        boolean inHunk = false;
        for (String l : lines) {
            if (l.startsWith("@@")) {
                inHunk = true;
                out.add(new Line(Type.HUNK, l));
            } else if (!inHunk) {
                if (!hasHunk) {
                    out.add(new Line(Type.CONTEXT, l));
                }
            } else if (l.startsWith("+")) {
                out.add(new Line(Type.ADDED, l));
            } else if (l.startsWith("-")) {
                out.add(new Line(Type.REMOVED, l));
            } else {
                out.add(new Line(Type.CONTEXT, l));
            }
        }
        return out;
    }
}
