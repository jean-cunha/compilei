package com.example.linha.project;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Reconhece mensagens comuns do git (em inglês) para a tela explicar em
 * português. Classe pura.
 */
public final class GitErrors {

    public enum Kind {
        AUTH, NON_FAST_FORWARD, REPO_NOT_FOUND, NO_NETWORK, TIMEOUT, CONFLICT,
        LOCAL_CHANGES, NO_REMOTE_BRANCH, NO_COMMITS, NO_IDENTITY, NOTHING_TO_COMMIT, OTHER
    }

    private static final Pattern USERINFO = Pattern.compile("([A-Za-z][A-Za-z0-9+.-]*://)[^/@\\s]+@");
    private static final Pattern TOKEN = Pattern.compile(
            "(ghp_|gho_|ghu_|ghs_|ghr_|github_pat_)[A-Za-z0-9_]+");

    private GitErrors() {
    }

    /** Esconde senha/token que apareçam numa linha de saída. */
    public static String redact(String line) {
        String s = USERINFO.matcher(line).replaceAll("$1***@");
        return TOKEN.matcher(s).replaceAll("***");
    }

    public static Kind classify(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            sb.append(l).append('\n');
        }
        String t = sb.toString().toLowerCase(java.util.Locale.ROOT);

        if (t.contains("please tell me who you are") || t.contains("unable to auto-detect email")
                || t.contains("empty ident name")) {
            return Kind.NO_IDENTITY;
        }
        if (t.contains("conflict") || t.contains("automatic merge failed")
                || t.contains("fix conflicts")) {
            return Kind.CONFLICT;
        }
        if (t.contains("would be overwritten by merge")
                || t.contains("please commit your changes or stash them")) {
            return Kind.LOCAL_CHANGES;
        }
        if (t.contains("authentication failed") || t.contains("could not read username")
                || t.contains("could not read password") || t.contains("invalid username or password")
                || t.contains("returned error: 401") || t.contains("returned error: 403")
                || t.contains("permission to") && t.contains("denied")
                || t.contains("bad credentials")) {
            return Kind.AUTH;
        }
        if (t.contains("repository not found") || t.contains("returned error: 404")
                || t.contains("does not appear to be a git repository")
                || t.contains("no such remote") || t.contains("not a valid repository name")) {
            return Kind.REPO_NOT_FOUND;
        }
        if (t.contains("could not resolve host") || t.contains("failed to connect")
                || t.contains("network is unreachable") || t.contains("connection timed out")
                || t.contains("connection refused") || t.contains("temporary failure in name resolution")
                || t.contains("could not connect")) {
            return Kind.NO_NETWORK;
        }
        if (t.contains("non-fast-forward") || t.contains("fetch first")
                || t.contains("updates were rejected") || t.contains("[rejected]")) {
            return Kind.NON_FAST_FORWARD;
        }
        if (t.contains("couldn't find remote ref") || t.contains("couldn't find remote branch")) {
            return Kind.NO_REMOTE_BRANCH;
        }
        if (t.contains("src refspec") || t.contains("does not have any commits yet")
                || t.contains("unknown revision or path") && t.contains("head")) {
            return Kind.NO_COMMITS;
        }
        if (t.contains("nothing to commit") || t.contains("no changes added to commit")) {
            return Kind.NOTHING_TO_COMMIT;
        }
        return Kind.OTHER;
    }
}
