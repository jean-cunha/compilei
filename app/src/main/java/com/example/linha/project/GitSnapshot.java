package com.example.linha.project;

import java.util.ArrayList;
import java.util.List;

/**
 * Tudo o que a tela precisa saber do Git, lido de uma única execução
 * ({@link Git#snapshot()}): identidade, remoto, estado e histórico.
 */
public final class GitSnapshot {

    public final String name;
    public final String email;
    /** Endereço do remoto "origin" sem senha; vazio se não houver. */
    public final String remote;
    public final GitStatus status;
    public final List<GitHistory.Entry> history;

    private GitSnapshot(String name, String email, String remote, GitStatus status,
                        List<GitHistory.Entry> history) {
        this.name = name;
        this.email = email;
        this.remote = remote;
        this.status = status;
        this.history = history;
    }

    public boolean hasIdentity() {
        return !name.isEmpty() && !email.isEmpty();
    }

    public boolean hasRemote() {
        return !remote.isEmpty();
    }

    public static GitSnapshot parse(List<String> lines) {
        String name = "";
        String email = "";
        String remote = "";
        List<String> status = new ArrayList<>();
        List<String> log = new ArrayList<>();
        List<String> current = null;
        for (String line : lines) {
            if (line.equals(Git.MARK_STATUS)) {
                current = status;
            } else if (line.equals(Git.MARK_LOG)) {
                current = log;
            } else if (current != null) {
                current.add(line);
            } else if (line.startsWith("nome=")) {
                name = line.substring(5).trim();
            } else if (line.startsWith("email=")) {
                email = line.substring(6).trim();
            } else if (line.startsWith("remote=")) {
                remote = GitStatus.stripCredentials(line.substring(7).trim());
            }
        }
        return new GitSnapshot(name, email, remote, GitStatus.parse(status), GitHistory.parse(log));
    }
}
