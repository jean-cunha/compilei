package com.example.linha.project;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Comandos de Git, executados pelo {@code git} de verdade dentro do Linux
 * (decisão 019). Cada método devolve um comando de shell pronto para rodar.
 */
public final class Git {

    /** Arquivo de credenciais do {@code credential.helper store}, dentro do Linux. */
    private static final String CREDENTIALS = "root/.git-credentials";

    private static final int MAX_NAME = 37;

    /** Marcadores que separam as partes da saída de {@link #snapshot()}. */
    static final String MARK_STATUS = "@@status";
    static final String MARK_LOG = "@@log";

    /** Nunca pedir usuário/senha pelo terminal: não há teclado ali, só falharia mudo. */
    private static final String NO_PROMPT = "GIT_TERMINAL_PROMPT=0 ";

    private Git() {
    }

    public static boolean isRepository(File project) {
        return new File(project, ".git").isDirectory();
    }

    /** Coloca um texto entre aspas simples para o shell, sem brechas. */
    public static String quote(String text) {
        return "'" + text.replace("'", "'\\''") + "'";
    }

    /**
     * Instala o git na primeira vez e garante a configuração básica.
     * {@code safe.directory '*'}: os arquivos pertencem ao usuário do app, não
     * ao root falso do proot, e o git recusaria o repositório.
     * {@code core.createObject rename}: o proot troca hard links por links
     * simbólicos (o Android proíbe hard links). O git cria objetos com link e
     * apaga a pasta temporária, o que deixaria links quebrados.
     */
    private static String ensureGit() {
        return "command -v git > /dev/null 2>&1 || { "
                + "echo '> Instalando o git (só na primeira vez)...'; "
                + "apk add --no-progress git > /tmp/apk-git.log 2>&1 "
                + "|| { cat /tmp/apk-git.log; exit 1; }; }; "
                + "git config --global --get safe.directory > /dev/null "
                + "|| git config --global --add safe.directory '*'; "
                + "git config --global --get credential.helper > /dev/null "
                + "|| git config --global credential.helper store; "
                + "git config --global --get core.createObject > /dev/null "
                + "|| git config --global core.createObject rename; ";
    }

    /** Roda {@code command} dentro da pasta do projeto. */
    public static String inProject(String linuxProjectPath, String command) {
        return ensureGit() + "cd " + quote(linuxProjectPath) + " && " + command;
    }

    public static String init() {
        return "git init -b main && "
                + "{ [ -f .gitignore ] || printf 'build/\\n' > .gitignore; } && "
                + "echo && git status --short";
    }

    public static String status() {
        return "git -c color.ui=false status";
    }

    /**
     * Lê de uma vez só identidade, remoto, estado ({@code status --porcelain -b})
     * e as últimas 30 versões. Use {@link GitSnapshot#parse} na saída.
     */
    public static String snapshot() {
        return "echo \"nome=$(git config user.name)\"; "
                + "echo \"email=$(git config user.email)\"; "
                + "echo \"remote=$(git remote get-url origin 2> /dev/null)\"; "
                + "echo '" + MARK_STATUS + "'; "
                + "git -c core.quotePath=false -c color.ui=false status --porcelain=v1 -b -uall 2> /dev/null; "
                + "echo '" + MARK_LOG + "'; "
                + "git -c color.ui=false log -n 30 --format='" + GitHistory.LOG_FORMAT + "' 2> /dev/null; "
                + "true";
    }

    /** Diferença de um arquivo já conhecido pelo git (modificado, apagado, renomeado). */
    public static String diffFile(String path, String oldPath) {
        String files = oldPath == null ? quote(path) : quote(oldPath) + " " + quote(path);
        return "{ git -c color.ui=false diff --no-ext-diff -M HEAD -- " + files + " 2> /dev/null "
                + "|| git -c color.ui=false diff --no-ext-diff -- " + files + "; } | head -n 2000";
    }

    /** Conteúdo de um arquivo novo, como diff contra "nada". */
    public static String diffNewFile(String path) {
        return "git -c color.ui=false diff --no-index -- /dev/null " + quote(path)
                + " | head -n 2000; true";
    }

    /** Confere se o remoto responde (endereço e token certos), sem baixar nada. */
    public static String checkRemote() {
        return NO_PROMPT + "timeout 40 git ls-remote --heads origin";
    }

    public static String log() {
        return "git -c color.ui=false log --oneline --decorate -n 30";
    }

    /** Adiciona tudo e faz o commit. Para antes se não houver identidade. */
    public static String commitAll(String message) {
        return "if [ -z \"$(git config user.name)\" ] || [ -z \"$(git config user.email)\" ]; then "
                + "echo '> Faltam seu nome e e-mail. Preencha o passo \"Quem é você\" da tela Git.'; "
                + "exit 1; fi; "
                + "git add -A && git commit -m " + quote(message);
    }

    /**
     * Arruma o endereço digitado pelo usuário: tira usuário/token embutidos,
     * completa "github.com/u/r" com https:// e recusa o que não parece endereço.
     * Devolve null se for inválido.
     */
    public static String normalizeRemoteUrl(String raw) {
        if (raw == null) {
            return null;
        }
        String url = GitStatus.stripCredentials(raw.trim());
        if (url.isEmpty() || url.matches(".*\\s.*")) {
            return null;
        }
        if (url.matches("^[A-Za-z][A-Za-z0-9+.-]*://.+") || url.startsWith("git@")
                || url.startsWith("/")) {
            return url;
        }
        if (url.contains(".") && url.contains("/")) {
            return "https://" + url;
        }
        return null;
    }

    /** Baixa as novidades do GitHub sem mexer nos arquivos (para contar o que falta baixar). */
    public static String fetch() {
        return NO_PROMPT + "timeout 20 git fetch --quiet origin";
    }

    public static String setRemote(String url) {
        return "git remote remove origin 2> /dev/null; "
                + "git remote add origin " + quote(url) + " && git remote -v";
    }

    public static String push() {
        return NO_PROMPT + "git push -u origin HEAD";
    }

    public static String pull() {
        return NO_PROMPT + "git pull --no-rebase --no-edit --allow-unrelated-histories "
                + "origin \"$(git branch --show-current)\" || { "
                + "if [ -n \"$(git ls-files -u)\" ]; then echo; "
                + "echo '> Conflito: os dois lados mudaram os mesmos arquivos. "
                + "Abra os arquivos com <<<<<<<, escolha o que fica, apague as marcas e faça um Commit.'; "
                + "fi; exit 1; }";
    }

    /**
     * Clona {@code url} para a pasta de projetos, com o nome {@code name}.
     * {@code --no-local}: caminhos locais usariam hard links, que falham no proot.
     */
    public static String clone(String linuxProjectsDir, String url, String name) {
        return ensureGit() + "cd " + quote(linuxProjectsDir) + " && "
                + "git clone --no-local " + quote(url) + " " + quote(name);
    }

    public static String setIdentity(String name, String email) {
        return ensureGit()
                + "git config --global user.name " + quote(name) + " && "
                + "git config --global user.email " + quote(email) + " && "
                + "echo \"> Identidade: $(git config --global user.name) <$(git config --global user.email)>\"";
    }

    /** Lê nome e e-mail já configurados, nas linhas "nome=..." e "email=...". */
    public static String readIdentity() {
        return ensureGit() + "echo \"nome=$(git config --global user.name)\"; "
                + "echo \"email=$(git config --global user.email)\"";
    }

    /** Pega nome e e-mail da saída de {@link #readIdentity()}; vazios se faltarem. */
    public static String[] parseIdentity(List<String> lines) {
        String name = "";
        String email = "";
        for (String line : lines) {
            if (line.startsWith("nome=")) {
                name = line.substring(5).trim();
            } else if (line.startsWith("email=")) {
                email = line.substring(6).trim();
            }
        }
        return new String[]{name, email};
    }

    /**
     * Guarda usuário e token (senha de aplicativo) do GitHub no formato do
     * {@code credential.helper store}. O arquivo fica na pasta privada do app,
     * com permissão só para o dono.
     */
    public static void saveGitHubToken(File rootfs, String user, String token) throws IOException {
        File file = new File(rootfs, CREDENTIALS);
        String line = "https://" + urlEncode(user) + ":" + urlEncode(token) + "@github.com\n";
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(line.getBytes(StandardCharsets.UTF_8));
        }
        //noinspection ResultOfMethodCallIgnored
        file.setReadable(false, false);
        //noinspection ResultOfMethodCallIgnored
        file.setReadable(true, true);
    }

    public static boolean hasGitHubToken(File rootfs) {
        return new File(rootfs, CREDENTIALS).length() > 0;
    }

    public static void removeGitHubToken(File rootfs) {
        //noinspection ResultOfMethodCallIgnored
        new File(rootfs, CREDENTIALS).delete();
    }

    /** Nome de projeto a partir da URL: ".../meu-repo.git" vira "meu-repo". */
    public static String projectNameFromUrl(String url) {
        String name = url.trim();
        while (name.endsWith("/")) {
            name = name.substring(0, name.length() - 1);
        }
        name = name.substring(name.lastIndexOf('/') + 1);
        if (name.endsWith(".git")) {
            name = name.substring(0, name.length() - 4);
        }
        name = name.replaceAll("[^A-Za-z0-9_-]", "_");
        if (name.length() > MAX_NAME) {
            name = name.substring(0, MAX_NAME);
        }
        return name.isEmpty() ? "repositorio" : name;
    }

    private static String urlEncode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
