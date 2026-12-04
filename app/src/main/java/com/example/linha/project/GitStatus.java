package com.example.linha.project;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Estado de um repositório, lido da saída de
 * {@code git status --porcelain=v1 -b}. Classe pura: não roda nada.
 */
public final class GitStatus {

    public enum Kind { NEW, MODIFIED, DELETED, RENAMED, CONFLICT }

    /** Um arquivo alterado. */
    public static final class Change {
        public final String path;
        /** Nome antigo, só quando o arquivo foi renomeado. */
        public final String oldPath;
        public final Kind kind;

        Change(String path, String oldPath, Kind kind) {
            this.path = path;
            this.oldPath = oldPath;
            this.kind = kind;
        }
    }

    /** Nome do ramo; "HEAD" se estiver solto. */
    public final String branch;
    public final boolean detached;
    /** false num repositório recém-criado, sem nenhum commit. */
    public final boolean hasCommits;
    /** Ramo remoto acompanhado (ex. origin/main); null se nunca foi enviado. */
    public final String upstream;
    public final boolean upstreamGone;
    public final int ahead;
    public final int behind;
    public final List<Change> changes;

    private GitStatus(String branch, boolean detached, boolean hasCommits, String upstream,
                      boolean upstreamGone, int ahead, int behind, List<Change> changes) {
        this.branch = branch;
        this.detached = detached;
        this.hasCommits = hasCommits;
        this.upstream = upstream;
        this.upstreamGone = upstreamGone;
        this.ahead = ahead;
        this.behind = behind;
        this.changes = Collections.unmodifiableList(changes);
    }

    public int conflictCount() {
        int n = 0;
        for (Change c : changes) {
            if (c.kind == Kind.CONFLICT) {
                n++;
            }
        }
        return n;
    }

    /** Estado de um lugar sem Git (ou antes de ler). */
    public static GitStatus empty() {
        return new GitStatus("", false, false, null, false, 0, 0, new ArrayList<>());
    }

    public static GitStatus parse(List<String> lines) {
        String branch = "";
        boolean detached = false;
        boolean hasCommits = true;
        String upstream = null;
        boolean gone = false;
        int ahead = 0;
        int behind = 0;
        List<Change> changes = new ArrayList<>();

        for (String line : lines) {
            if (line.startsWith("## ")) {
                String rest = line.substring(3).trim();
                String counts = "";
                int bracket = rest.indexOf(" [");
                if (bracket >= 0) {
                    counts = rest.substring(bracket + 2);
                    rest = rest.substring(0, bracket);
                }
                if (rest.startsWith("No commits yet on ")) {
                    hasCommits = false;
                    rest = rest.substring("No commits yet on ".length());
                } else if (rest.startsWith("Initial commit on ")) {
                    hasCommits = false;
                    rest = rest.substring("Initial commit on ".length());
                }
                if (rest.startsWith("HEAD (no branch)")) {
                    detached = true;
                    branch = "HEAD";
                } else {
                    int dots = rest.indexOf("...");
                    if (dots >= 0) {
                        branch = rest.substring(0, dots);
                        upstream = rest.substring(dots + 3);
                    } else {
                        branch = rest;
                    }
                }
                if (counts.contains("gone")) {
                    gone = true;
                }
                ahead = numberAfter(counts, "ahead ");
                behind = numberAfter(counts, "behind ");
            } else if (line.length() >= 4 && line.charAt(2) == ' ') {
                Change change = parseChange(line);
                if (change != null) {
                    changes.add(change);
                }
            }
        }
        return new GitStatus(branch, detached, hasCommits, upstream, gone, ahead, behind, changes);
    }

    private static int numberAfter(String text, String label) {
        int at = text.indexOf(label);
        if (at < 0) {
            return 0;
        }
        int i = at + label.length();
        int end = i;
        while (end < text.length() && Character.isDigit(text.charAt(end))) {
            end++;
        }
        try {
            return Integer.parseInt(text.substring(i, end));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static Change parseChange(String line) {
        char x = line.charAt(0);
        char y = line.charAt(1);
        if (x == '!' && y == '!') {
            return null;
        }
        String path = line.substring(3);
        String oldPath = null;
        Kind kind;
        String xy = "" + x + y;
        if (xy.equals("??")) {
            kind = Kind.NEW;
        } else if (xy.equals("DD") || xy.equals("AU") || xy.equals("UD")
                || xy.equals("UA") || xy.equals("DU") || xy.equals("AA") || xy.equals("UU")) {
            kind = Kind.CONFLICT;
        } else if (x == 'R' || y == 'R') {
            kind = Kind.RENAMED;
        } else if (x == 'D' || y == 'D') {
            kind = Kind.DELETED;
        } else if (x == 'A' || y == 'A') {
            kind = Kind.NEW;
        } else {
            kind = Kind.MODIFIED;
        }
        if (kind == Kind.RENAMED) {
            int arrow = path.indexOf(" -> ");
            if (arrow >= 0) {
                oldPath = unquote(path.substring(0, arrow));
                path = path.substring(arrow + 4);
            }
        }
        return new Change(unquote(path), oldPath, kind);
    }

    /** Tira as aspas que o git põe em nomes com caracteres especiais. */
    static String unquote(String path) {
        if (path.length() < 2 || path.charAt(0) != '"' || path.charAt(path.length() - 1) != '"') {
            return path;
        }
        String s = path.substring(1, path.length() - 1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case 't': out.append('\t'); break;
                    case 'n': out.append('\n'); break;
                    default: out.append(n);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Endereço do remoto para mostrar: sem senha/token, sem "https://" e sem
     * ".git". Ex.: "github.com/usuario/repo". Vazio vira null.
     */
    public static String prettyRemote(String url) {
        if (url == null || url.trim().isEmpty()) {
            return null;
        }
        String s = stripCredentials(url.trim());
        int scheme = s.indexOf("://");
        if (scheme >= 0) {
            s = s.substring(scheme + 3);
        } else {
            // git@github.com:usuario/repo.git
            int at = s.indexOf('@');
            int colon = s.indexOf(':');
            if (at >= 0 && colon > at && !s.startsWith("/")) {
                s = s.substring(at + 1, colon) + "/" + s.substring(colon + 1);
            }
        }
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.endsWith(".git")) {
            s = s.substring(0, s.length() - 4);
        }
        return s.isEmpty() ? null : s;
    }

    /** Remove "usuario:token@" de uma URL, para nunca guardar nem mostrar o token. */
    public static String stripCredentials(String url) {
        return url.replaceFirst("^([A-Za-z][A-Za-z0-9+.-]*://)[^/@\\s]+@", "$1");
    }
}
