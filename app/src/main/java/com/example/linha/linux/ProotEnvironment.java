package com.example.linha.linux;

import android.content.Context;
import android.os.Build;

import com.example.linha.project.Git;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Linux Alpine rodando via proot dentro da pasta de dados do app.
 *
 * <p>O proot vem dentro do APK como {@code libproot.so}, junto com o loader e
 * as bibliotecas dele (build do Termux, feito para o Android). O sistema de
 * arquivos do Alpine é baixado no primeiro uso (decisão 006).</p>
 *
 * <p>Por que o proot do Termux e não o do Alpine: o proot do Alpine usa a
 * chamada {@code fork} antiga, que o Android bloqueia em x86_64 (SIGSYS).</p>
 */
public class ProotEnvironment implements LinuxEnvironment {

    /** Versão fixa do Alpine. Trocar aqui atualiza o ambiente de quem instalar depois. */
    public static final String ALPINE_BRANCH = "v3.24";
    public static final String ALPINE_VERSION = "3.24.4";

    /** Pacote do JDK. Ver decisão 016: o 17 é o que inicia de forma confiável no proot. */
    public static final String JDK_PACKAGE = "openjdk17-jdk";
    public static final String JAVA_HOME = "/usr/lib/jvm/java-17-openjdk";

    /** Onde a pasta de projetos aparece dentro do Linux. */
    public static final String PROJECTS_IN_LINUX = "/root/projetos";

    private static final String PATH =
            JAVA_HOME + "/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin";

    private final File rootfs;
    private final File prootTmp;
    private final File downloadDir;
    private final File prootBinary;
    private final File projectsDir;
    private final Context app;

    public ProotEnvironment(Context context) {
        Context app = context.getApplicationContext();
        this.app = app;
        this.projectsDir = new File(app.getFilesDir(), "projetos");
        this.rootfs = new File(app.getFilesDir(), "alpine");
        this.prootTmp = new File(app.getCacheDir(), "proot-tmp");
        this.downloadDir = app.getCacheDir();
        this.prootBinary = new File(app.getApplicationInfo().nativeLibraryDir, "libproot.so");
    }

    /** Pasta do Alpine vista pelo Android. */
    public File getRootfs() {
        return rootfs;
    }

    @Override
    public boolean isInstalled() {
        return new File(rootfs, ".pocketdev-installed").exists();
    }

    /** Diz se o JDK já está instalado dentro do Alpine. */
    public boolean isJdkInstalled() {
        return new File(rootfs, JAVA_HOME.substring(1) + "/bin/javac").exists();
    }

    /**
     * Deixa o ambiente pronto para compilar: instala o Alpine e o JDK, pulando
     * o que já estiver instalado. Bloqueia a thread até terminar.
     */
    public void setUp(OutputListener out) throws IOException, InterruptedException {
        if (!isInstalled()) {
            install(out);
        }
        if (!isJdkInstalled()) {
            out.onLine("Instalando " + JDK_PACKAGE + " (cerca de 100 MB)...");
            int code = run("apk update && apk add --no-progress " + JDK_PACKAGE, out);
            if (code != 0 || !isJdkInstalled()) {
                throw new IOException("A instalação do JDK falhou (código " + code + ").");
            }
        }
        out.onLine("Ambiente pronto.");
    }

    @Override
    public void install(OutputListener out) throws IOException {
        String arch = alpineArch();
        String file = "alpine-minirootfs-" + ALPINE_VERSION + "-" + arch + ".tar.gz";
        String url = "https://dl-cdn.alpinelinux.org/alpine/" + ALPINE_BRANCH
                + "/releases/" + arch + "/" + file;

        File archive = new File(downloadDir, file);
        out.onLine("Baixando " + url);
        download(url, archive, out);

        out.onLine("Extraindo para " + rootfs.getAbsolutePath());
        if (rootfs.exists()) {
            deleteRecursively(rootfs);
        }
        int entries = TarGzExtractor.extract(archive, rootfs);
        out.onLine("Extraídos " + entries + " itens.");
        //noinspection ResultOfMethodCallIgnored
        archive.delete();

        // O Android não tem /etc/resolv.conf; sem isso o apk não acha os servidores.
        writeText(new File(rootfs, "etc/resolv.conf"), "nameserver 8.8.8.8\nnameserver 1.1.1.1\n");
        writeText(new File(rootfs, ".pocketdev-installed"), ALPINE_VERSION + "\n");
        out.onLine("Alpine " + ALPINE_VERSION + " instalado.");
    }

    @Override
    public int run(String command, OutputListener out) throws IOException, InterruptedException {
        // Enquanto o comando roda, o serviço em primeiro plano segura o app (decisão 008).
        Object token = LinuxService.begin(app);
        try {
            Process process = startProcess(command);
            process.getOutputStream().close(); // sem entrada pelo teclado
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    out.onLine(line);
                }
            }
            return process.waitFor();
        } finally {
            LinuxService.end(app, token);
        }
    }

    @Override
    public LinuxProcess start(String command, LinuxProcess.Listener listener) throws IOException {
        // O marcador é registrado antes do processo existir: assim o fim dele
        // nunca chega antes do começo, mesmo se o comando terminar na hora.
        Object token = LinuxService.begin(app);
        Process process;
        try {
            process = startProcess(command);
        } catch (IOException | RuntimeException e) {
            LinuxService.end(app, token);
            throw e;
        }
        LinuxProcess linuxProcess = new LinuxProcess(process, new LinuxProcess.Listener() {
            @Override
            public void onOutput(String text) {
                listener.onOutput(text);
            }

            @Override
            public void onExit(int exitCode) {
                LinuxService.end(app, token);
                listener.onExit(exitCode);
            }
        });
        LinuxService.attach(token, linuxProcess);
        return linuxProcess;
    }

    @Override
    public File getProjectsDir() {
        return projectsDir;
    }

    @Override
    public String toLinuxPath(File file) {
        String base = projectsDir.getAbsolutePath();
        String path = file.getAbsolutePath();
        if (!path.equals(base) && !path.startsWith(base + File.separator)) {
            throw new IllegalArgumentException("Fora da pasta de projetos: " + file);
        }
        return PROJECTS_IN_LINUX + path.substring(base.length());
    }

    /** Liga o proot rodando {@code /bin/sh -c command}, com saída e erro juntos. */
    private Process startProcess(String command) throws IOException {
        prepare();
        List<String> cmd = buildArgs(prootBinary.getAbsolutePath(), rootfs.getAbsolutePath(),
                projectsDir.getAbsolutePath(), "dumb", command);
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        env.clear();
        for (String pair : prootEnv()) {
            int eq = pair.indexOf('=');
            env.put(pair.substring(0, eq), pair.substring(eq + 1));
        }
        return pb.start();
    }

    /** Confere o Alpine e cria as pastas que o proot precisa. */
    private void prepare() throws IOException {
        if (!isInstalled()) {
            throw new IOException("O Alpine ainda não foi instalado.");
        }
        mkdirs(prootTmp);
        mkdirs(projectsDir);
        // xdg-open e afins: o link pedido pelo Linux abre no navegador do Android.
        LinkOpener.get().ensure(app, rootfs);
        // sudo, apt e apt-get para quem vem do Ubuntu.
        Shims.ensure(rootfs);
    }

    /** Variáveis do processo do proot (o ambiente do Android, não o do Linux). */
    private String[] prootEnv() {
        // Bibliotecas e loader do proot ficam em nativeLibraryDir (empacotados como lib*.so).
        String libDir = prootBinary.getParent();
        return new String[]{
                "PROOT_TMP_DIR=" + prootTmp.getAbsolutePath(),
                "LD_LIBRARY_PATH=" + libDir,
                "PROOT_LOADER=" + libDir + "/libproot-loader.so",
                "HOME=" + rootfs.getAbsolutePath()};
    }

    /** Argumentos do proot até o comando; sem Android. */
    static List<String> buildArgs(String prootPath, String rootfs, String projectsDir,
                                  String term, String command) {
        List<String> cmd = new ArrayList<>();
        cmd.add(prootPath);
        cmd.add("--kill-on-exit");
        cmd.add("--link2symlink");   // o Android não deixa criar hard links
        cmd.add("-0");               // finge ser root (necessário para o apk)
        cmd.add("-r");
        cmd.add(rootfs);
        cmd.add("-b");
        cmd.add("/dev");
        cmd.add("-b");
        cmd.add("/proc");
        cmd.add("-b");
        cmd.add("/sys");
        // A pasta de projetos fica fora do Alpine e aparece lá dentro em /root/projetos.
        // Assim o editor (Android) e o compilador (Linux) mexem nos mesmos arquivos.
        cmd.add("-b");
        cmd.add(projectsDir + ":" + PROJECTS_IN_LINUX);
        cmd.add("-w");
        cmd.add("/root");
        // Começa com um ambiente limpo: as variáveis do Android não fazem sentido no Alpine.
        cmd.add("/usr/bin/env");
        cmd.add("-i");
        cmd.add("HOME=/root");
        cmd.add("USER=root");
        cmd.add("PATH=" + PATH);
        cmd.add("JAVA_HOME=" + JAVA_HOME);
        cmd.add("TERM=" + term);
        if (!"dumb".equals(term)) {
            cmd.add("COLORTERM=truecolor");
        }
        cmd.add("LANG=C.UTF-8");
        cmd.add("BROWSER=xdg-open");
        cmd.add("PIP_BREAK_SYSTEM_PACKAGES=1");   // pip install funciona sem venv
        cmd.add("TMPDIR=/tmp");
        cmd.add("/bin/sh");
        cmd.add("-c");
        cmd.add(command);
        return cmd;
    }

    /** Como iniciar um processo com pseudo-terminal (a biblioteca do Termux cria o PTY). */
    public static final class PtyCommand {
        public final String executable;  // caminho do libproot.so
        public final String cwd;         // getFilesDir()
        public final String[] args;      // args[0] = executable (é o argv[0])
        public final String[] env;       // PROOT_TMP_DIR, LD_LIBRARY_PATH, PROOT_LOADER, HOME

        PtyCommand(String executable, String cwd, String[] args, String[] env) {
            this.executable = executable;
            this.cwd = cwd;
            this.args = args;
            this.env = env;
        }
    }

    /** Monta o comando do terminal de verdade (TERM=xterm-256color). */
    public PtyCommand ptyCommand(String shellCommand) throws IOException {
        prepare();
        List<String> cmd = buildArgs(prootBinary.getAbsolutePath(), rootfs.getAbsolutePath(),
                projectsDir.getAbsolutePath(), "xterm-256color", shellCommand);
        return new PtyCommand(prootBinary.getAbsolutePath(), app.getFilesDir().getAbsolutePath(),
                cmd.toArray(new String[0]), prootEnv());
    }

    /** Comando que abre o shell interativo numa pasta (caminho dentro do Linux). */
    public static String interactiveShell(String linuxDir) {
        return "cd " + Git.quote(linuxDir) + " 2>/dev/null; "
                + "if [ -x /bin/bash ]; then exec /bin/bash -l; else exec /bin/ash -l; fi";
    }

    /** Grava o profile.d do app no Alpine. Roda de novo a cada sessão. */
    public void writeProfile() throws IOException {
        File dir = new File(rootfs, "etc/profile.d");
        mkdirs(dir);
        String script = "export JAVA_HOME=" + JAVA_HOME + "\n"
                + "case \":$PATH:\" in\n"
                + "  *\":$JAVA_HOME/bin:\"*) ;;\n"
                + "  *) export PATH=\"$JAVA_HOME/bin:$PATH\" ;;\n"
                + "esac\n"
                + "PS1='\\[\\033[1;32m\\]\\w\\[\\033[0m\\] # '\n"
                + "alias ls='ls --color=auto'\n"
                + "if [ -f /root/.compilei/ia.env ]; then . /root/.compilei/ia.env; fi\n";
        writeText(new File(dir, "compilei.sh"), script);
    }

    /** Registra no serviço algo que roda fora do {@link #start} (o terminal). */
    public Object registerExternal(Stoppable s) {
        Object token = LinuxService.begin(app);
        LinuxService.attach(token, s);
        return token;
    }

    public void unregisterExternal(Object token) {
        LinuxService.end(app, token);
    }

    private static void mkdirs(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Não consegui criar " + dir);
        }
    }

    /** Nome da arquitetura no padrão do Alpine. */
    public static String alpineArch() throws IOException {
        for (String abi : Build.SUPPORTED_ABIS) {
            switch (abi) {
                case "arm64-v8a":
                    return "aarch64";
                case "x86_64":
                    return "x86_64";
                default:
                    // continua procurando
            }
        }
        throw new IOException("Arquitetura não suportada: " + String.join(", ", Build.SUPPORTED_ABIS));
    }

    private static void download(String url, File dest, OutputListener out) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(20_000);
        conn.setReadTimeout(60_000);
        int code = conn.getResponseCode();
        if (code != HttpURLConnection.HTTP_OK) {
            conn.disconnect();
            throw new IOException("Download falhou: HTTP " + code);
        }
        long total = conn.getContentLengthLong();
        long done = 0;
        int lastPercent = -10;
        try (InputStream in = conn.getInputStream(); OutputStream os = new FileOutputStream(dest)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                os.write(buf, 0, n);
                done += n;
                if (total > 0) {
                    int percent = (int) (done * 100 / total);
                    if (percent >= lastPercent + 10) {
                        lastPercent = percent;
                        out.onLine("  " + percent + "% (" + done / 1024 + " KB)");
                    }
                }
            }
        } finally {
            conn.disconnect();
        }
    }

    private static void writeText(File file, String text) throws IOException {
        try (OutputStream os = new FileOutputStream(file)) {
            os.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    static void deleteRecursively(File file) {
        // Não segue links simbólicos: apaga o link, não o destino.
        if (file.isDirectory() && !isSymlink(file)) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static boolean isSymlink(File file) {
        return java.nio.file.Files.isSymbolicLink(file.toPath());
    }
}
