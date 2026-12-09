package com.example.linha.project;

import java.io.File;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Escolhe o que executar num projeto e monta o comando de shell de cada
 * linguagem (decisão 024). Sem dependência do Android.
 */
public final class Runner {

    /** O que vai ser executado. */
    public static final class Target {
        public final Language language;
        public final File entry;
        /** Nome completo da classe; só em Java. */
        public final String mainClass;
        /** Módulo Maven da classe (onde o {@code mvn} roda); {@code null} em Java comum. */
        public final Maven.Module module;

        public Target(Language language, File entry, String mainClass) {
            this(language, entry, mainClass, null);
        }

        public Target(Language language, File entry, String mainClass, Maven.Module module) {
            this.language = language;
            this.entry = entry;
            this.mainClass = mainClass;
            this.module = module;
        }
    }

    /** Porta do servidor das páginas Web (decisão 031). */
    public static final int WEB_PORT = 8080;

    private Runner() {
    }

    /**
     * Escolhe o alvo: o arquivo aberto, se der para executar; senão uma
     * classe Java com main, um arquivo de nome convencional ou o primeiro
     * arquivo executável.
     *
     * @param open arquivo aberto no editor, ou {@code null}
     * @return o alvo, ou {@code null} se não houver nada para executar
     */
    public static Target find(File project, File open) throws IOException {
        if (open != null && !open.isFile()) {
            open = null;
        }
        if (open != null) {
            Target web = webTarget(project, open);
            if (web != null) {
                return web;
            }
        }
        Language lang = open == null ? null : Language.forRunnableFile(open.getName());
        if (lang == Language.JAVA || lang == null) {
            Target maven = mavenTarget(project, open);
            if (maven != null) {
                return maven;
            }
        }
        if (lang == Language.JAVA) {
            File m = Projects.findMainFile(project, open);
            if (m != null) {
                return new Target(Language.JAVA, m, Projects.mainClassOf(m));
            }
        } else if (lang != null) {
            if (!lang.needsMain() || lang.hasMain(readSafe(open))) {
                return new Target(lang, open, null);
            }
            List<File> same = new ArrayList<>();
            Projects.listFiles(project, same);
            same.sort((a, b) -> a.getPath().compareTo(b.getPath()));
            File first = null;
            for (File f : same) {
                if (Language.forRunnableFile(f.getName()) != lang || !lang.hasMain(readSafe(f))) {
                    continue;
                }
                if (f.getName().equals(lang.entryFileName())) {
                    first = f;
                    break;
                }
                if (first == null) {
                    first = f;
                }
            }
            return new Target(lang, first != null ? first : open, null);
        } else {
            File m = Projects.findMainFile(project, null);
            if (m != null) {
                return new Target(Language.JAVA, m, Projects.mainClassOf(m));
            }
        }

        for (File dir : new File[]{Projects.sourceDir(project), project}) {
            for (String name : Language.ENTRY_NAMES) {
                File f = new File(dir, name);
                if (f.isFile()) {
                    return new Target(Language.forRunnableFile(name), f, null);
                }
            }
        }

        File rootIndex = new File(project, Language.WEB.entryFileName());
        if (rootIndex.isFile()) {
            return new Target(Language.WEB, rootIndex, null);
        }

        List<File> all = new ArrayList<>();
        Projects.listFiles(project, all);
        all.sort((a, b) -> a.getPath().compareTo(b.getPath()));
        for (File f : all) {
            Language l = Language.forRunnableFile(f.getName());
            if (l != null && l != Language.JAVA && l != Language.WEB && (!l.needsMain() || l.hasMain(readSafe(f)))) {
                return new Target(l, f, null);
            }
        }
        return null;
    }

    /**
     * Alvo num projeto Maven (o pom pode estar numa subpasta). O arquivo aberto,
     * se tiver {@code main} e não for de {@code src/test}, vence; senão vale a
     * classe com {@code @SpringBootApplication} (ou a primeira com {@code main})
     * de {@code src/main/java} do módulo do arquivo aberto, do pom da raiz ou do
     * primeiro pom até 3 níveis abaixo. Devolve {@code null} se não é Maven.
     */
    private static Target mavenTarget(File project, File open) throws IOException {
        if (open != null && open.getName().endsWith(".java") && !Maven.isTestSource(project, open)
                && Language.JAVA.hasMain(readSafe(open))) {
            Maven.Module m = Maven.findModule(project, open);
            return m == null ? null : new Target(Language.JAVA, open, Projects.mainClassOf(open), m);
        }
        List<File> dirs = new ArrayList<>();
        if (open != null) {
            Maven.Module m = Maven.findModule(project, open);
            if (m != null) {
                dirs.add(m.dir);
            }
        }
        if (Maven.isMaven(project)) {
            if (!dirs.contains(project)) {
                dirs.add(project);
            }
        } else if (!Maven.isGradle(project)) {
            dirs.addAll(Maven.findPomDirsBelow(project));
        }
        for (File dir : dirs) {
            Maven.MainFound found = Maven.findMain(project, dir);
            if (found != null) {
                Maven.Module m = Maven.findModule(project, found.file);
                return new Target(Language.JAVA, found.file, Projects.mainClassOf(found.file), m);
            }
        }
        return null;
    }

    /**
     * Porta do servidor web que o programa avisou na saída (Tomcat, Netty, Jetty
     * ou Undertow, como no Spring Boot), ou 0 se ainda não avisou.
     */
    public static int serverPortIn(CharSequence output) {
        Matcher m = SERVER_PORT.matcher(output);
        while (m.find()) {
            try {
                int port = Integer.parseInt(m.group(1));
                if (port >= 1 && port <= 65535) {
                    return port;
                }
            } catch (NumberFormatException ignored) {
                // número enorme: não é porta
            }
        }
        return 0;
    }

    /** Endereço da prévia de um servidor que o programa abriu numa porta. */
    public static String serverUrl(int port) {
        return "http://127.0.0.1:" + port + "/";
    }

    /** O número precisa ser seguido de algo, para não ler uma porta cortada no meio. */
    private static final Pattern SERVER_PORT = Pattern.compile(
            "(?:Tomcat|Netty|Jetty|Undertow) started on port(?:\\(s\\))?:?\\s+(\\d+)(?=[\\s(,])");

    /**
     * Alvo Web para o arquivo aberto: {@code .html} ele mesmo; {@code .css}
     * a página da raiz; {@code .js} a página da raiz, se o projeto não for Node.
     */
    private static Target webTarget(File project, File open) {
        String name = open.getName().toLowerCase(Locale.ROOT);
        File rootIndex = new File(project, Language.WEB.entryFileName());
        if (name.endsWith(".html") || name.endsWith(".htm")) {
            return new Target(Language.WEB, open, null);
        }
        if (name.endsWith(".css")) {
            if (rootIndex.isFile()) {
                return new Target(Language.WEB, rootIndex, null);
            }
            List<File> all = new ArrayList<>();
            Projects.listFiles(project, all);
            all.sort((a, b) -> a.getPath().compareTo(b.getPath()));
            for (File f : all) {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (n.endsWith(".html") || n.endsWith(".htm")) {
                    return new Target(Language.WEB, f, null);
                }
            }
            return null;
        }
        if (Language.forRunnableFile(name) == Language.JAVASCRIPT && rootIndex.isFile()
                && !new File(project, "package.json").isFile()) {
            return new Target(Language.WEB, rootIndex, null);
        }
        return null;
    }

    /** Endereço da página no servidor local; {@code index.html} da raiz vira só "/". */
    public static String webUrl(File project, File entry) {
        String rel = relativePath(project, entry);
        String base = "http://127.0.0.1:" + WEB_PORT + "/";
        if (rel.equals("index.html")) {
            return base;
        }
        StringBuilder sb = new StringBuilder(base);
        String[] parts = rel.split("/");
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append('/');
            }
            try {
                sb.append(URLEncoder.encode(parts[i], "UTF-8").replace("+", "%20"));
            } catch (UnsupportedEncodingException e) {
                sb.append(parts[i]);
            }
        }
        return sb.toString();
    }

    /** Lê o arquivo; se não der (grande, binário), conta como vazio. */
    private static String readSafe(File file) {
        try {
            return Projects.isEditableText(file) ? Projects.readText(file) : "";
        } catch (IOException e) {
            return "";
        }
    }

    /** Pasta (dentro do Linux) onde ficam os arquivos da compilação. */
    public static String buildDir(File project) {
        return "/tmp/pocketdev/" + project.getName();
    }

    /** Caminho relativo à raiz do projeto, sempre com {@code /}. */
    static String relativePath(File project, File file) {
        return project.toPath().relativize(file.toPath()).toString().replace(File.separatorChar, '/');
    }

    /** Arquivos que o compilador de C, C++ ou Go recebe junto com a entrada. */
    static List<File> filesToCompile(File project, Target t) throws IOException {
        List<File> out = new ArrayList<>();
        out.add(t.entry);
        if (t.language == Language.C || t.language == Language.CPP) {
            List<File> all = new ArrayList<>();
            Projects.listFiles(project, all);
            all.sort((a, b) -> a.getPath().compareTo(b.getPath()));
            for (File f : all) {
                if (!f.equals(t.entry) && Language.forRunnableFile(f.getName()) == t.language
                        && !t.language.hasMain(readSafe(f))) {
                    out.add(f);
                }
            }
        } else if (t.language == Language.GO) {
            File[] siblings = t.entry.getParentFile().listFiles();
            if (siblings != null) {
                List<File> list = new ArrayList<>();
                for (File f : siblings) {
                    String n = f.getName();
                    if (f.isFile() && n.endsWith(".go") && !n.endsWith("_test.go")
                            && !f.equals(t.entry) && !Language.GO.hasMain(readSafe(f))) {
                        list.add(f);
                    }
                }
                list.sort((a, b) -> a.getName().compareTo(b.getName()));
                out.addAll(list);
            }
        }
        return out;
    }

    /**
     * Instala o Xvnc e as fontes na primeira vez e liga a tela virtual.
     *
     * <p>O Xvnc é servidor gráfico (X11) e servidor VNC num processo só. O app
     * se conecta nele pela porta local para mostrar a tela. A extensão MIT-SHM
     * fica desligada porque o Android não tem memória compartilhada System V.
     * Como o proot roda com --kill-on-exit, o Xvnc morre junto com o programa.</p>
     */
    public static String screenSetup(String screenSize) {
        return "if [ ! -x /usr/bin/Xvnc ]; then "
                + "echo '> Instalando a tela virtual (só na primeira vez, cerca de 40 MB)...'; "
                + "apk add --no-progress tigervnc font-dejavu > /tmp/apk-tela.log 2>&1 "
                + "|| { cat /tmp/apk-tela.log; exit 1; }; fi; "
                + "pkill -x Xvnc 2>/dev/null; rm -f /tmp/.X1-lock /tmp/.X11-unix/X1; "
                + "mkdir -p /tmp/.X11-unix; "
                + "Xvnc :1 -geometry " + screenSize + " -depth 24 -SecurityTypes None "
                + "-localhost -rfbport " + Projects.VNC_PORT + " -AlwaysShared -extension MIT-SHM "
                + "> /tmp/xvnc.log 2>&1 & "
                + "i=0; while [ ! -e /tmp/.X11-unix/X1 ] && [ $i -lt 100 ]; do sleep 0.1; i=$((i+1)); done; "
                + "[ -e /tmp/.X11-unix/X1 ] || { echo '> A tela virtual não iniciou:'; cat /tmp/xvnc.log; exit 1; }; "
                + "export DISPLAY=:1; ";
    }

    /**
     * Comando de shell que prepara, compila (se preciso) e executa o alvo.
     *
     * @param linuxProjectPath caminho do projeto dentro do Linux
     * @param maxMemoryMb      memória máxima (só vale para Java)
     * @param screenSize       tamanho da tela virtual, ou {@code null} sem janela
     */
    public static String buildCommand(File project, String linuxProjectPath, Target t,
                                      int maxMemoryMb, String screenSize) throws IOException {
        if (t.language == Language.JAVA) {
            Maven.Module module = t.module != null ? t.module : Maven.rootModule(project);
            if (module != null) {
                return Maven.buildRunCommand(project, linuxProjectPath, module, t.mainClass,
                        Maven.hasSpringBootApplication(readSafe(t.entry)), maxMemoryMb, screenSize);
            }
            return Projects.buildRunCommand(project, linuxProjectPath, t.mainClass, maxMemoryMb,
                    screenSize);
        }
        if (t.language == Language.WEB) {
            // pkill pelo nome do programa: com "-f" ele mataria o próprio shell deste comando.
            return t.language.installSnippet()
                    + "cd " + Git.quote(linuxProjectPath) + " && "
                    + "pkill -x busybox-extras 2>/dev/null; "
                    + "echo '> Página em http://127.0.0.1:" + WEB_PORT + "/' && "
                    + "echo '> Toque em Parar para desligar o servidor.' && echo && "
                    + "exec busybox-extras httpd -f -v -p 127.0.0.1:" + WEB_PORT + " -h .";
        }
        String rel = relativePath(project, t.entry);
        String q = Git.quote(rel);
        String run = "echo " + Git.quote("> Executando " + rel) + " && echo && ";
        // Kit gráfico (tkinter, SDL2, LÖVE...): instala o que falta e liga a tela virtual.
        Gui.Kit kit = Gui.detect(project, t);
        StringBuilder cmd = new StringBuilder(t.language.installSnippet());
        cmd.append(Gui.setupSnippet(kit, t.language));
        if (screenSize != null && t.language != Language.SHELL) {
            cmd.append(screenSetup(screenSize));
        }
        cmd.append("cd ").append(Git.quote(linuxProjectPath)).append(" && ")
                .append("B=").append(Git.quote(buildDir(project))).append(" && ")
                .append("rm -rf \"$B\" && mkdir -p \"$B\" && ");
        switch (t.language) {
            case PYTHON:
                cmd.append(run).append("exec python3 -u ").append(q);
                break;
            case JAVASCRIPT:
                cmd.append(run).append("exec node ").append(q);
                break;
            case LUA:
                if (kit == Gui.Kit.LOVE) {
                    // LÖVE roda a pasta do main.lua (conf.lua é opcional).
                    File dir = t.entry.getParentFile();
                    String rel2 = dir == null || dir.equals(project) ? "" : relativePath(project, dir);
                    if (!rel2.isEmpty()) {
                        cmd.append("cd ").append(Git.quote(rel2)).append(" && ");
                    }
                    cmd.append("echo ").append(Git.quote("> Executando LÖVE em "
                            + (rel2.isEmpty() ? "." : rel2))).append(" && echo && exec love .");
                    break;
                }
                cmd.append(run).append("exec lua5.4 -e 'io.stdout:setvbuf(\"no\")' ").append(q);
                break;
            case SHELL:
                cmd.append(run).append("exec sh ").append(q);
                break;
            case C:
            case CPP:
                cmd.append("printf '%s\\n' '#include <stdio.h>' "
                        + "'static void __attribute__((constructor)) pocketdev_sem_buffer(void) "
                        + "{ setvbuf(stdout, 0, _IONBF, 0); }' > \"$B/sem_buffer.c\" && ")
                        .append("echo '> Compilando...' && ")
                        .append(t.language == Language.C ? "gcc" : "g++")
                        .append(" -o \"$B/programa\"");
                for (File f : filesToCompile(project, t)) {
                    cmd.append(' ').append(Git.quote(relativePath(project, f)));
                }
                cmd.append(" \"$B/sem_buffer.c\"")
                        .append(t.language == Language.C ? " -lm" : "");
                if (kit != null && !kit.compileFlags.isEmpty()) {
                    cmd.append(' ').append(kit.compileFlags);
                }
                cmd.append("")
                        .append(" && ").append(run).append("exec \"$B/programa\"");
                break;
            case GO:
                cmd.append("export GOCACHE=/root/.cache/go-build GOTMPDIR=\"$B/tmp\" "
                        + "GOTOOLCHAIN=local GOFLAGS=-buildvcs=false && "
                        + "mkdir -p \"$B/tmp\" /root/.cache/go-build && "
                        + "echo '> Compilando...' && go build -o \"$B/programa\"");
                for (File f : filesToCompile(project, t)) {
                    cmd.append(' ').append(Git.quote(relativePath(project, f)));
                }
                cmd.append(" && ").append(run).append("exec \"$B/programa\"");
                break;
            default:
                throw new IOException("Linguagem sem execução: " + t.language.label);
        }
        return cmd.toString();
    }
}
