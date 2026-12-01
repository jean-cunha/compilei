package com.example.linha.project;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Assistentes de IA que rodam no terminal do Linux (decisão 027). Cada um usa a
 * interface original da ferramenta; aqui ficam só os comandos. Sem Android.
 */
public final class Assistants {

    public enum Assistant { CLAUDE, GEMINI, CODEX, OPENCODE }

    /** Versão fixa do pacote nativo (musl) do Claude Code publicado no npm. */
    public static final String CLAUDE_VERSION = "2.1.333";

    private static final String ENV_FILE = "root/.compilei/ia.env";
    private static final String LEGACY_FILE = "root/.pocketdev-claude-env";
    private static final String ENV_IN_LINUX = "/root/.compilei/ia.env";

    private Assistants() {
    }

    /** Nome curto e estável, usado nas chaves de sessão. */
    public static String id(Assistant a) {
        return a.name().toLowerCase(java.util.Locale.ROOT);
    }

    public static String label(Assistant a) {
        switch (a) {
            case CLAUDE:
                return "Claude Code";
            case GEMINI:
                return "Gemini CLI";
            case CODEX:
                return "Codex (ChatGPT)";
            default:
                return "OpenCode";
        }
    }

    /** Caminho do programa dentro do Alpine, sem a barra inicial. */
    public static String binPath(Assistant a) {
        switch (a) {
            case CLAUDE:
                return "usr/local/bin/claude";
            case GEMINI:
                return "usr/local/bin/gemini";
            case CODEX:
                return "usr/local/bin/codex";
            default:
                return "usr/local/bin/opencode";
        }
    }

    public static boolean isInstalled(File rootfs, Assistant a) {
        // Os do npm são links simbólicos para a pasta lib; o link só resolve dentro do proot.
        File f = new File(rootfs, binPath(a));
        return a == Assistant.CLAUDE ? f.canExecute()
                : f.exists() || Files.isSymbolicLink(f.toPath());
    }

    private static String npmPackage(Assistant a) {
        switch (a) {
            case GEMINI:
                return "@google/gemini-cli";
            case CODEX:
                return "@openai/codex";
            default:
                return "opencode-ai";
        }
    }

    private static String npmVersion(Assistant a) {
        switch (a) {
            case GEMINI:
                return "0.71.1";
            case CODEX:
                return "0.172.0";
            default:
                return "1.19.6";
        }
    }

    private static String binName(Assistant a) {
        return binPath(a).substring(binPath(a).lastIndexOf('/') + 1);
    }

    /** Comando de instalação, com a saída à mostra (roda no terminal). */
    public static String installCommand(Assistant a, String alpineArch) {
        if (a == Assistant.CLAUDE) {
            String npmArch = "aarch64".equals(alpineArch) ? "arm64" : "x64";
            String url = "https://registry.npmjs.org/@anthropic-ai/claude-code-linux-" + npmArch
                    + "-musl/-/claude-code-linux-" + npmArch + "-musl-" + CLAUDE_VERSION + ".tgz";
            return "echo '> Instalando o Claude Code (só na primeira vez, cerca de 180 MB)...'; "
                    + "apk add --no-progress libgcc libstdc++ ripgrep && "
                    + "mkdir -p /usr/local/bin && "
                    + "wget -O- " + Git.quote(url) + " | tar -xzO package/claude > /usr/local/bin/claude.tmp && "
                    + "chmod 755 /usr/local/bin/claude.tmp && mv /usr/local/bin/claude.tmp /usr/local/bin/claude && "
                    + "claude --version && echo '> Claude Code instalado.'";
        }
        String name = label(a);
        return "echo '> Instalando Node.js e npm (só na primeira vez)...'; "
                + "{ command -v npm >/dev/null 2>&1 || apk add --no-progress nodejs npm "
                + "|| { apk update && apk add --no-progress nodejs npm; }; } && "
                + "echo '> Instalando " + name + " (só na primeira vez, pode demorar)...' && "
                + "npm install -g --no-fund --no-audit " + npmPackage(a) + "@" + npmVersion(a) + " && "
                + binName(a) + " --version && echo '> " + name + " instalado.'";
    }

    /** Comando que abre o assistente na pasta do projeto (caminho dentro do Linux). */
    public static String openCommand(Assistant a, String linuxProjectPath) {
        String base = "[ -f " + ENV_IN_LINUX + " ] && . " + ENV_IN_LINUX + "; "
                + "cd " + Git.quote(linuxProjectPath) + " && export DISABLE_AUTOUPDATER=1 && ";
        switch (a) {
            case CLAUDE:
                return base + "export USE_BUILTIN_RIPGREP=0 && "
                        + "echo '> Dica: digite /login para entrar com a assinatura (Pro/Max).' && "
                        + "exec claude";
            case GEMINI:
                return base + "export NO_BROWSER=true && exec gemini";
            case CODEX:
                return base + "{ [ -f /root/.codex/auth.json ] || [ -n \"$OPENAI_API_KEY\" ] "
                        + "|| codex login --device-auth; } && exec codex";
            default:
                return base + "echo '> Dica: para escolher o provedor, rode opencode auth login.' && "
                        + "exec opencode";
        }
    }

    /** Remove o programa. O login guardado em /root/.claude, .gemini etc. fica. */
    public static String removeCommand(Assistant a) {
        if (a == Assistant.CLAUDE) {
            return "rm -f /usr/local/bin/claude";
        }
        return "npm uninstall -g " + npmPackage(a);
    }

    /** Variável da chave de API, ou {@code null} se o assistente não usa. */
    public static String keyVariable(Assistant a) {
        switch (a) {
            case CLAUDE:
                return "ANTHROPIC_API_KEY";
            case GEMINI:
                return "GEMINI_API_KEY";
            case CODEX:
                return "OPENAI_API_KEY";
            default:
                return null;
        }
    }

    // ------------------------------------------------------------- chaves

    private static String prefix(String variable) {
        return "export " + variable + "=";
    }

    private static List<String> readLines(File file) throws IOException {
        List<String> lines = new ArrayList<>();
        if (file.isFile()) {
            for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
                if (!line.trim().isEmpty()) {
                    lines.add(line);
                }
            }
        }
        return lines;
    }

    private static void writeLines(File file, List<String> lines) throws IOException {
        File dir = file.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Não consegui criar " + dir);
        }
        if (lines.isEmpty()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            sb.append(line).append('\n');
        }
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
        // Só o dono lê e escreve (permissão 600).
        //noinspection ResultOfMethodCallIgnored
        file.setReadable(false, false);
        //noinspection ResultOfMethodCallIgnored
        file.setWritable(false, false);
        //noinspection ResultOfMethodCallIgnored
        file.setReadable(true, true);
        //noinspection ResultOfMethodCallIgnored
        file.setWritable(true, true);
    }

    private static void putLine(List<String> lines, String variable, String value) {
        removeVariable(lines, variable);
        lines.add(prefix(variable) + Git.quote(value.trim()));
    }

    private static void removeVariable(List<String> lines, String variable) {
        String p = prefix(variable);
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (lines.get(i).startsWith(p)) {
                lines.remove(i);
            }
        }
    }

    /** Guarda a chave de API em root/.compilei/ia.env (lido pelo profile.d). */
    public static void saveKey(File rootfs, Assistant a, String value) throws IOException {
        String variable = keyVariable(a);
        if (variable == null) {
            throw new IllegalArgumentException("Este assistente não usa chave.");
        }
        File file = new File(rootfs, ENV_FILE);
        List<String> lines = readLines(file);
        putLine(lines, variable, value);
        writeLines(file, lines);
    }

    public static void removeKey(File rootfs, Assistant a) throws IOException {
        String variable = keyVariable(a);
        if (variable == null) {
            return;
        }
        File file = new File(rootfs, ENV_FILE);
        List<String> lines = readLines(file);
        removeVariable(lines, variable);
        writeLines(file, lines);
    }

    public static boolean hasKey(File rootfs, Assistant a) {
        String variable = keyVariable(a);
        if (variable == null) {
            return false;
        }
        try {
            String p = prefix(variable);
            for (String line : readLines(new File(rootfs, ENV_FILE))) {
                if (line.startsWith(p)) {
                    return true;
                }
            }
        } catch (IOException ignored) {
            // sem arquivo legível: sem chave
        }
        return false;
    }

    /** Move a credencial do Claude guardada pela versão antiga para o ia.env. */
    public static void migrateLegacy(File rootfs) {
        File legacy = new File(rootfs, LEGACY_FILE);
        if (!legacy.isFile()) {
            return;
        }
        try {
            File file = new File(rootfs, ENV_FILE);
            List<String> lines = readLines(file);
            for (String line : readLines(legacy)) {
                if (!line.startsWith("export ")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq > 0) {
                    removeVariable(lines, line.substring("export ".length(), eq));
                    lines.add(line);
                }
            }
            writeLines(file, lines);
        } catch (IOException e) {
            return; // tenta de novo na próxima vez
        }
        //noinspection ResultOfMethodCallIgnored
        legacy.delete();
    }
}
