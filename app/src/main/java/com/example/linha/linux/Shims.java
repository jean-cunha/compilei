package com.example.linha.linux;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Atalhos em /usr/local/bin para quem vem do Ubuntu: {@code sudo} (já somos
 * root) e {@code apt}/{@code apt-get} (traduzem para o {@code apk} do Alpine,
 * com os nomes de pacote trocados). Mesmo padrão do {@link LinkOpener}.
 */
public final class Shims {

    /** Comandos que viram o script de apt. */
    static final String[] APT_COMMANDS = {"apt", "apt-get"};

    /** Nome do pacote no Ubuntu/Debian para o do Alpine (vários pacotes separados por espaço). */
    private static final Map<String, String> PACKAGES = new LinkedHashMap<>();

    private static void p(String ubuntu, String alpine) {
        PACKAGES.put(ubuntu, alpine);
    }

    static {
        p("python3-tk", "python3-tkinter");
        p("python3-pip", "py3-pip");
        p("python3-venv", "python3");
        p("python3-dev", "python3-dev");
        p("python3-pygame", "py3-pygame");
        p("python3-numpy", "py3-numpy");
        p("build-essential", "build-base");
        p("pkg-config", "pkgconf");
        p("libgtk-3-dev", "gtk+3.0-dev");
        p("libsdl2-dev", "sdl2-dev");
        p("freeglut3-dev", "freeglut-dev");
        p("default-jdk", "openjdk21");
        p("default-jre", "openjdk21");
        p("openjdk-17-jdk", "openjdk21");
        p("openjdk-21-jdk", "openjdk21");
        p("nodejs", "nodejs");
        p("npm", "npm");
        p("golang", "go");
        p("golang-go", "go");
        p("lua5.4", "lua5.4");
        p("love", "love");
        p("mysql-server", "mariadb mariadb-client");
        p("mariadb-server", "mariadb mariadb-client");
        p("mysql-client", "mariadb-client");
        p("sqlite3", "sqlite");
        p("libsqlite3-dev", "sqlite-dev");
        p("net-tools", "net-tools");
        p("iputils-ping", "iputils");
        p("dnsutils", "bind-tools");
        p("openssh-client", "openssh-client");
        p("g++", "g++");
        p("gcc", "gcc");
        p("make", "make");
        p("cmake", "cmake");
        p("git", "git");
        p("curl", "curl");
        p("wget", "wget");
        p("vim", "vim");
        p("nano", "nano");
        p("htop", "htop");
        p("zip", "zip");
        p("unzip", "unzip");
    }

    private Shims() {
    }

    /** Nome(s) do Alpine para um pacote do Ubuntu; sem tradução, o mesmo nome. */
    public static String translate(String ubuntuName) {
        String a = PACKAGES.get(ubuntuName);
        return a != null ? a : ubuntuName;
    }

    /** Tabela de tradução (somente leitura). */
    public static Map<String, String> table() {
        return java.util.Collections.unmodifiableMap(PACKAGES);
    }

    /** Script do {@code sudo}: ignora opções e roda o comando, porque já somos root. */
    public static String sudoScript() {
        return "#!/bin/sh\n"
                + "# Compilei: sudo de mentira. Já somos root neste Linux.\n"
                + "modo=''\n"
                + "so_opcao=0\n"
                + "while [ $# -gt 0 ]; do\n"
                + "  case \"$1\" in\n"
                + "    -i) modo=login; shift;;\n"
                + "    -s) modo=shell; shift;;\n"
                + "    -k|-K|-v|-n|-E|-H|-S|-b|-A|-B|-P) so_opcao=1; shift;;\n"
                + "    -u|-g|-p|-C|-D|-R|-T|-U|-r|-t|-h) shift; [ $# -gt 0 ] && shift;;\n"
                + "    --) shift; break;;\n"
                + "    -*) shift;;\n"
                + "    *) break;;\n"
                + "  esac\n"
                + "done\n"
                + "if [ $# -eq 0 ]; then\n"
                + "  case \"$modo\" in\n"
                + "    login) exec sh -l;;\n"
                + "    shell) exec sh;;\n"
                + "  esac\n"
                + "  [ $so_opcao = 1 ] && exit 0\n"
                + "  echo 'Uso: sudo [-i|-s] comando [argumentos]'\n"
                + "  echo '(neste Linux você já é root; o sudo só roda o comando)'\n"
                + "  exit 1\n"
                + "fi\n"
                + "if [ \"$1\" = su ] && [ $# -le 2 ]; then exec sh -l; fi\n"
                + "case \"$modo\" in\n"
                + "  login) exec sh -l -c \"$*\";;\n"
                + "  shell) exec sh -c \"$*\";;\n"
                + "esac\n"
                + "exec \"$@\"\n";
    }

    /** Script do {@code apt} e do {@code apt-get}, gerado a partir da tabela de tradução. */
    public static String aptScript() {
        StringBuilder sb = new StringBuilder();
        sb.append("#!/bin/sh\n")
                .append("# Compilei: apt/apt-get em cima do apk (este Linux é Alpine).\n")
                .append("traduz() {\n")
                .append("  case \"$1\" in\n");
        for (Map.Entry<String, String> e : PACKAGES.entrySet()) {
            sb.append("    ").append(e.getKey()).append(") echo '").append(e.getValue()).append("';;\n");
        }
        sb.append("    *) echo \"$1\";;\n")
                .append("  esac\n")
                .append("}\n")
                .append("cmd=''\n")
                .append("instalados=0\n")
                .append("pacotes=''\n")
                .append("for a in \"$@\"; do\n")
                .append("  case \"$a\" in\n")
                .append("    --installed) instalados=1;;\n")
                .append("    -*) ;;\n")
                .append("    *) if [ -z \"$cmd\" ]; then cmd=\"$a\"; else pacotes=\"$pacotes $a\"; fi;;\n")
                .append("  esac\n")
                .append("done\n")
                .append("nomes=''\n")
                .append("for p in $pacotes; do nomes=\"$nomes $(traduz \"$p\")\"; done\n")
                .append("aviso() { echo \"> Este Linux é Alpine: usando $*\"; }\n")
                .append("# Roda o apk mostrando a saída; se algum pacote não existir, sugere a busca.\n")
                .append("roda() {\n")
                .append("  rm -f /tmp/apt-shim.rc\n")
                .append("  { \"$@\" 2>&1; echo $? > /tmp/apt-shim.rc; } | tee /tmp/apt-shim.log\n")
                .append("  rc=$(cat /tmp/apt-shim.rc 2>/dev/null); rc=${rc:-1}\n")
                .append("  if [ \"$rc\" != 0 ]; then\n")
                .append("    for f in $(sed -n 's/^ *\\([^ ]*\\) (no such package).*/\\1/p' /tmp/apt-shim.log); do\n")
                .append("      echo \"Pacote $f não existe no Alpine. Procure com: apk search $f\"\n")
                .append("    done\n")
                .append("  fi\n")
                .append("  return $rc\n")
                .append("}\n")
                .append("precisa() { [ -n \"$pacotes\" ] || { echo \"Uso: apt $cmd <pacote>\"; exit 1; }; }\n")
                .append("case \"$cmd\" in\n")
                .append("  update) aviso apk update; roda apk update; exit $?;;\n")
                .append("  upgrade|full-upgrade|dist-upgrade) aviso apk upgrade; roda apk upgrade; exit $?;;\n")
                .append("  install) precisa; aviso apk add$nomes; roda apk add $nomes; exit $?;;\n")
                .append("  remove|purge) precisa; aviso apk del$nomes; roda apk del $nomes; exit $?;;\n")
                .append("  autoremove|autoclean|clean) echo '> Nada a limpar: o apk não deixa pacotes sobrando.'; exit 0;;\n")
                .append("  search) precisa; aviso apk search$pacotes; apk search $pacotes; exit $?;;\n")
                .append("  show) precisa; aviso apk info -a$nomes; apk info -a $nomes; exit $?;;\n")
                .append("  list)\n")
                .append("    if [ $instalados = 1 ]; then aviso apk info; apk info; else aviso apk list; apk list $nomes; fi\n")
                .append("    exit $?;;\n")
                .append("  *) echo 'Uso: apt update | upgrade | install | remove | search | show | list --installed'\n")
                .append("     echo '(este Linux é Alpine: no fundo, tudo vira apk)'\n")
                .append("     exit 1;;\n")
                .append("esac\n");
        return sb.toString();
    }

    /** Grava um script em {@code bin} só se mudou e deixa executável. */
    private static void write(File bin, String name, String content) throws IOException {
        byte[] want = content.getBytes(StandardCharsets.UTF_8);
        File f = new File(bin, name);
        if (!f.isFile() || !Arrays.equals(Files.readAllBytes(f.toPath()), want)) {
            Files.write(f.toPath(), want);
        }
        //noinspection ResultOfMethodCallIgnored
        f.setExecutable(true, false);
    }

    /** Grava sudo, apt e apt-get em /usr/local/bin do Linux. Seguro de repetir. */
    public static void ensure(File rootfs) throws IOException {
        File bin = new File(rootfs, "usr/local/bin");
        if (!bin.isDirectory() && !bin.mkdirs()) {
            throw new IOException("Não consegui criar " + bin);
        }
        write(bin, "sudo", sudoScript());
        String apt = aptScript();
        for (String name : APT_COMMANDS) {
            write(bin, name, apt);
        }
    }
}
