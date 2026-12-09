package com.example.linha.project;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Linguagens que o app sabe executar (decisão 024). Sem dependência do Android,
 * para testar na JVM.
 */
public enum Language {
    JAVA("Java", new String[]{"java"}, new String[0]),
    PYTHON("Python", new String[]{"py"}, new String[]{"pyw"}),
    C("C", new String[]{"c"}, new String[]{"h"}),
    CPP("C++", new String[]{"cpp", "cc", "cxx"}, new String[]{"hpp", "hh"}),
    JAVASCRIPT("JavaScript", new String[]{"js", "mjs", "cjs"}, new String[0]),
    GO("Go", new String[]{"go"}, new String[0]),
    LUA("Lua", new String[]{"lua"}, new String[0]),
    SHELL("Shell", new String[]{"sh"}, new String[0]),
    /** Página Web: não compila nem executa; o app serve a pasta (decisão 031). */
    WEB("HTML/CSS", new String[]{"html", "htm"}, new String[]{"css"});

    /** Nomes convencionais do arquivo de entrada, em ordem de preferência. */
    public static final String[] ENTRY_NAMES = {
            "main.py", "main.c", "main.cpp", "index.js", "main.js", "main.go", "main.lua", "main.sh"};

    private static final Pattern JAVA_MAIN =
            Pattern.compile("static\\s+(public\\s+)?void\\s+main\\s*\\(");
    private static final Pattern C_MAIN = Pattern.compile("\\b(?:int|void)\\s+main\\s*\\(");
    private static final Pattern GO_MAIN = Pattern.compile("(?m)^\\s*func\\s+main\\s*\\(\\s*\\)");

    private static final Pattern JAVAC_ERROR = Pattern.compile("(?m)^.+\\.java:\\d+: error:");
    /** Erro de compilação no formato do Maven: {@code [ERROR] /caminho/Arquivo.java:[12,5] mensagem}. */
    private static final Pattern MAVEN_ERROR =
            Pattern.compile("(?m)^\\[ERROR\\] .+\\.java:\\[\\d+,\\d+\\] ");
    private static final Pattern C_ERROR =
            Pattern.compile("(?m)^[^\\s:][^:\\n]*:\\d+:\\d+: (?:fatal )?error:");
    private static final Pattern C_LINK_ERROR =
            Pattern.compile("(?m): (?:undefined reference to|multiple definition of) ");
    private static final Pattern PY_TRACE =
            Pattern.compile("(?m)^\\s*File \"[^\"]+\", line \\d+");
    private static final Pattern PY_ERROR =
            Pattern.compile("(?m)^(?:[A-Za-z_][\\w.]*)?(?:Error|Exception)(?::.*)?$");
    private static final Pattern JS_ERROR =
            Pattern.compile("(?m)^(?:[A-Za-z_$][\\w$]*)?(?:Error|Exception)\\b[^\\n]*\\n\\s+at ");
    private static final Pattern GO_ERROR = Pattern.compile("(?m)^\\S+\\.go:\\d+:\\d+: ");
    private static final Pattern GO_PANIC = Pattern.compile("(?m)^panic: ");
    private static final Pattern LUA_ERROR = Pattern.compile("(?m)^lua5\\.4: [^\\n:]+:\\d+: ");
    private static final Pattern SH_ERROR = Pattern.compile("(?m)^[^\\n:]+: line \\d+: ");

    /** Texto da barra de status e do diálogo de novo projeto. */
    public final String label;
    private final String[] runnable;
    private final String[] other;

    Language(String label, String[] runnable, String[] other) {
        this.label = label;
        this.runnable = runnable;
        this.other = other;
    }

    /** Qualquer extensão conhecida (inclusive .h e .hpp); {@code null} se desconhecida. */
    public static Language forFileName(String name) {
        String ext = extensionOf(name);
        if (ext == null) {
            return null;
        }
        for (Language l : values()) {
            if (contains(l.runnable, ext) || contains(l.other, ext)) {
                return l;
            }
        }
        return null;
    }

    /** Só extensões que dá para executar (sem cabeçalhos). */
    public static Language forRunnableFile(String name) {
        String ext = extensionOf(name);
        if (ext == null) {
            return null;
        }
        for (Language l : values()) {
            if (contains(l.runnable, ext)) {
                return l;
            }
        }
        return null;
    }

    private static String extensionOf(String name) {
        if (name == null) {
            return null;
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return null;
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static boolean contains(String[] list, String ext) {
        for (String s : list) {
            if (s.equals(ext)) {
                return true;
            }
        }
        return false;
    }

    /** Precisa de uma função principal para executar. */
    public boolean needsMain() {
        return this == JAVA || this == C || this == CPP || this == GO;
    }

    /** Tem uma etapa de compilação antes de executar. */
    public boolean compiles() {
        return needsMain();
    }

    /** Diz se o código tem a função principal (ignorando comentários). */
    public boolean hasMain(String code) {
        Pattern p = mainPattern();
        if (p == null) {
            return true;
        }
        return p.matcher(stripComments(code)).find();
    }

    private Pattern mainPattern() {
        switch (this) {
            case JAVA:
                return JAVA_MAIN;
            case C:
            case CPP:
                return C_MAIN;
            case GO:
                return GO_MAIN;
            default:
                return null;
        }
    }

    /** Tira comentários de bloco e de linha no estilo C. */
    public static String stripComments(String code) {
        return code.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\n]*", "");
    }

    public String entryFileName() {
        switch (this) {
            case JAVA:
                return "Main.java";
            case PYTHON:
                return "main.py";
            case C:
                return "main.c";
            case CPP:
                return "main.cpp";
            case JAVASCRIPT:
                return "index.js";
            case GO:
                return "main.go";
            case LUA:
                return "main.lua";
            case WEB:
                return "index.html";
            default:
                return "main.sh";
        }
    }

    /** Arquivos extras criados junto com o de entrada: pares {nome, conteúdo}. */
    public String[][] extraFiles() {
        if (this != WEB) {
            return new String[0][];
        }
        return new String[][]{
                {"style.css", ""
                        + "body {\n"
                        + "  margin: 0;\n"
                        + "  min-height: 100vh;\n"
                        + "  display: flex;\n"
                        + "  flex-direction: column;\n"
                        + "  align-items: center;\n"
                        + "  justify-content: center;\n"
                        + "  gap: 16px;\n"
                        + "  background: #121218;\n"
                        + "  color: #e8e8ee;\n"
                        + "  font-family: system-ui, sans-serif;\n"
                        + "}\n"
                        + "\n"
                        + "button {\n"
                        + "  padding: 12px 24px;\n"
                        + "  border: 0;\n"
                        + "  border-radius: 12px;\n"
                        + "  background: #7c6cf6;\n"
                        + "  color: #fff;\n"
                        + "  font-size: 16px;\n"
                        + "}\n"},
                {"script.js", ""
                        + "const botao = document.querySelector(\"button\");\n"
                        + "const titulo = document.querySelector(\"h1\");\n"
                        + "\n"
                        + "botao.addEventListener(\"click\", () => {\n"
                        + "  titulo.textContent = \"Você clicou!\";\n"
                        + "});\n"}};
    }

    /** Exemplo que lê o nome pelo teclado. */
    public String template() {
        switch (this) {
            case JAVA:
                return ""
                        + "import java.util.Scanner;\n"
                        + "\n"
                        + "public class Main {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        Scanner in = new Scanner(System.in);\n"
                        + "        System.out.print(\"Qual é o seu nome? \");\n"
                        + "        String nome = in.nextLine();\n"
                        + "        System.out.println(\"Olá, \" + nome + \"!\");\n"
                        + "    }\n"
                        + "}\n";
            case PYTHON:
                return ""
                        + "nome = input(\"Qual é o seu nome? \")\n"
                        + "print(f\"Olá, {nome}!\")\n";
            case C:
                return ""
                        + "#include <stdio.h>\n"
                        + "#include <string.h>\n"
                        + "\n"
                        + "int main(void) {\n"
                        + "    char nome[100];\n"
                        + "    printf(\"Qual é o seu nome? \");\n"
                        + "    if (fgets(nome, sizeof(nome), stdin) == NULL) {\n"
                        + "        nome[0] = '\\0';\n"
                        + "    }\n"
                        + "    nome[strcspn(nome, \"\\n\")] = '\\0';\n"
                        + "    printf(\"Olá, %s!\\n\", nome);\n"
                        + "    return 0;\n"
                        + "}\n";
            case CPP:
                return ""
                        + "#include <iostream>\n"
                        + "#include <string>\n"
                        + "\n"
                        + "int main() {\n"
                        + "    std::string nome;\n"
                        + "    std::cout << \"Qual é o seu nome? \";\n"
                        + "    std::getline(std::cin, nome);\n"
                        + "    std::cout << \"Olá, \" << nome << \"!\" << std::endl;\n"
                        + "    return 0;\n"
                        + "}\n";
            case JAVASCRIPT:
                return ""
                        + "const readline = require(\"readline\");\n"
                        + "\n"
                        + "const rl = readline.createInterface({ input: process.stdin, output: process.stdout });\n"
                        + "rl.question(\"Qual é o seu nome? \", (nome) => {\n"
                        + "  console.log(`Olá, ${nome}!`);\n"
                        + "  rl.close();\n"
                        + "  // No app a entrada fica aberta; sem isto o Node espera para sempre.\n"
                        + "  process.stdin.destroy();\n"
                        + "});\n";
            case GO:
                return ""
                        + "package main\n"
                        + "\n"
                        + "import (\n"
                        + "\t\"bufio\"\n"
                        + "\t\"fmt\"\n"
                        + "\t\"os\"\n"
                        + "\t\"strings\"\n"
                        + ")\n"
                        + "\n"
                        + "func main() {\n"
                        + "\tfmt.Print(\"Qual é o seu nome? \")\n"
                        + "\tnome, _ := bufio.NewReader(os.Stdin).ReadString('\\n')\n"
                        + "\tfmt.Printf(\"Olá, %s!\\n\", strings.TrimSpace(nome))\n"
                        + "}\n";
            case LUA:
                return ""
                        + "io.write(\"Qual é o seu nome? \")\n"
                        + "local nome = io.read(\"l\")\n"
                        + "print(\"Olá, \" .. (nome or \"\") .. \"!\")\n";
            case WEB:
                return ""
                        + "<!DOCTYPE html>\n"
                        + "<html lang=\"pt-BR\">\n"
                        + "<head>\n"
                        + "  <meta charset=\"utf-8\">\n"
                        + "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
                        + "  <title>Minha página</title>\n"
                        + "  <link rel=\"stylesheet\" href=\"style.css\">\n"
                        + "</head>\n"
                        + "<body>\n"
                        + "  <h1>Olá!</h1>\n"
                        + "  <button>Clique aqui</button>\n"
                        + "  <script src=\"script.js\"></script>\n"
                        + "</body>\n"
                        + "</html>\n";
            default:
                return ""
                        + "#!/bin/sh\n"
                        + "printf \"Qual é o seu nome? \"\n"
                        + "read nome\n"
                        + "echo \"Olá, $nome!\"\n";
        }
    }

    /** Trecho de shell que instala o que falta na primeira vez ({@code ""} se nada). */
    public String installSnippet() {
        switch (this) {
            case PYTHON:
                return install("command -v python3", "python3", "/tmp/apk-python.log",
                        "> Instalando Python (só na primeira vez)...");
            case C:
                return install("gcc --version && [ -e /usr/include/stdio.h ]", "gcc musl-dev",
                        "/tmp/apk-c.log", "> Instalando o compilador C (só na primeira vez)...");
            case CPP:
                return install("g++ --version && [ -e /usr/include/stdio.h ]", "g++ musl-dev",
                        "/tmp/apk-cpp.log", "> Instalando o compilador C++ (só na primeira vez)...");
            case JAVASCRIPT:
                return install("command -v node", "nodejs", "/tmp/apk-node.log",
                        "> Instalando o Node.js (só na primeira vez)...");
            case GO:
                return install("command -v go", "go", "/tmp/apk-go.log",
                        "> Instalando o Go (só na primeira vez, é grande e pode demorar)...");
            case LUA:
                return install("command -v lua5.4", "lua5.4", "/tmp/apk-lua.log",
                        "> Instalando o Lua (só na primeira vez)...");
            case WEB:
                return install("command -v busybox-extras", "busybox-extras", "/tmp/apk-web.log",
                        "> Instalando o servidor da página (só na primeira vez)...");
            default:
                return "";
        }
    }

    /** Instala o Maven e o JDK 17 (o do app) na primeira vez. */
    public static String mavenInstallSnippet() {
        return mavenInstallSnippet(Integer.parseInt(Maven.JAVA_VERSION));
    }

    /** Instala o Maven e o JDK indicado ({@code openjdk<N>-jdk}) na primeira vez. */
    public static String mavenInstallSnippet(int jdk) {
        String pkg = jdk == Integer.parseInt(Maven.JAVA_VERSION)
                ? Maven.jdkPackage() : "openjdk" + jdk + "-jdk";
        String what = jdk == Integer.parseInt(Maven.JAVA_VERSION)
                ? "o Maven" : "o Maven e o JDK " + jdk;
        return install("command -v mvn && [ -x " + Maven.javaHome(jdk) + "/bin/javac ]",
                "maven " + pkg, "/tmp/apk-maven.log",
                "> Instalando " + what + " (só na primeira vez)...");
    }

    private static String install(String check, String pkgs, String log, String message) {
        // Instala; se o binário ainda não roda (ex.: hard links no proot), tenta apk fix.
        String test = "{ " + check + "; } > /dev/null 2>&1";
        return "if ! " + test + "; then "
                + "echo " + Git.quote(message) + "; "
                + "{ apk add --no-progress " + pkgs + " > " + log + " 2>&1 "
                + "|| { apk update > " + log + " 2>&1 && apk add --no-progress " + pkgs
                + " >> " + log + " 2>&1; }; }; "
                + test + " "
                + "|| { apk fix --no-progress " + pkgs + " >> " + log + " 2>&1; " + test + "; } "
                + "|| { cat " + log + "; exit 1; }; fi; ";
    }

    /** Quantos erros do compilador ou do interpretador a saída mostra. */
    public int countErrors(CharSequence output) {
        switch (this) {
            case JAVA:
                return count(JAVAC_ERROR, output) + count(MAVEN_ERROR, output);
            case C:
            case CPP:
                return count(C_ERROR, output) + count(C_LINK_ERROR, output);
            case PYTHON:
                return PY_TRACE.matcher(output).find() ? count(PY_ERROR, output) : 0;
            case JAVASCRIPT:
                return count(JS_ERROR, output);
            case GO:
                return count(GO_ERROR, output) + count(GO_PANIC, output);
            case LUA:
                return count(LUA_ERROR, output);
            case WEB:
                return 0;
            default:
                return count(SH_ERROR, output);
        }
    }

    private static int count(Pattern p, CharSequence text) {
        Matcher m = p.matcher(text);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }
}
