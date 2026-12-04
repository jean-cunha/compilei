package com.example.linha.project;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Projetos do usuário (Java e outras linguagens, decisão 024).
 *
 * <p>Num projeto Java o código fica em {@code src/}; nos outros, na raiz. A
 * compilação gera a saída em {@code /tmp/pocketdev/<projeto>} dentro do Linux,
 * nunca dentro da pasta do projeto.</p>
 */
public final class Projects {

    /** Nomes simples evitam problemas com aspas e espaços no shell. */
    private static final Pattern PROJECT_NAME = Pattern.compile("[A-Za-z0-9_-]{1,40}");
    private static final Pattern JAVA_IDENTIFIER = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");
    private static final Pattern PACKAGE_DECL =
            Pattern.compile("^\\s*package\\s+([A-Za-z0-9_.$]+)\\s*;", Pattern.MULTILINE);
    /** Nome de arquivo comum: sem espaços nem caracteres que atrapalham o shell. */
    private static final Pattern SAFE_FILE_NAME =
            Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_.+-]{0,99}");

    private static final Set<String> JAVA_KEYWORDS = new HashSet<>(Arrays.asList(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
            "const", "continue", "default", "do", "double", "else", "enum", "extends", "final",
            "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
            "interface", "long", "native", "new", "package", "private", "protected", "public",
            "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "try", "void", "volatile", "while",
            "true", "false", "null", "var"));

    /** Extensões que não são de linguagem, mas o editor aceita criar. */
    private static final Set<String> TEXT_EXTENSIONS = new HashSet<>(Arrays.asList(
            "txt", "md", "json", "csv", "xml", "html", "htm", "css", "yml", "yaml", "toml",
            "ini", "cfg", "properties", "sql"));

    private static final int MAX_LISTED_FILES = 2000;
    private static final long MAX_EDITABLE_BYTES = 1_000_000;

    private Projects() {
    }

    public static boolean isValidProjectName(String name) {
        return PROJECT_NAME.matcher(name).matches();
    }

    /** Projetos existentes, em ordem alfabética. */
    public static List<File> list(File projectsDir) {
        File[] dirs = projectsDir.listFiles(File::isDirectory);
        if (dirs == null) {
            return new ArrayList<>();
        }
        Arrays.sort(dirs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return new ArrayList<>(Arrays.asList(dirs));
    }

    /** Cria um projeto Java com um {@code Main.java} de exemplo. */
    public static File create(File projectsDir, String name) throws IOException {
        return create(projectsDir, name, Language.JAVA);
    }

    /**
     * Cria um projeto com o arquivo de exemplo da linguagem. Em Java fica em
     * {@code src/Main.java}; nas outras, na raiz do projeto.
     */
    public static File create(File projectsDir, String name, Language lang) throws IOException {
        if (!isValidProjectName(name)) {
            throw new IOException("Use só letras, números, - e _ (sem espaços).");
        }
        File dir = new File(projectsDir, name);
        if (dir.exists()) {
            throw new IOException("Já existe um projeto chamado " + name + ".");
        }
        File where = lang == Language.JAVA ? new File(dir, "src") : dir;
        if (!where.mkdirs()) {
            throw new IOException("Não consegui criar " + where);
        }
        writeText(new File(where, lang.entryFileName()), lang.template());
        for (String[] extra : lang.extraFiles()) {
            writeText(new File(where, extra[0]), extra[1]);
        }
        return dir;
    }

    /**
     * Cria um projeto a partir de um modelo com janela (ver {@link Gui#templates()}):
     * o arquivo principal do modelo na raiz do projeto.
     */
    public static File createWithTemplate(File projectsDir, String name, Gui.Template t)
            throws IOException {
        if (!isValidProjectName(name)) {
            throw new IOException("Use só letras, números, - e _ (sem espaços).");
        }
        File dir = new File(projectsDir, name);
        if (dir.exists()) {
            throw new IOException("Já existe um projeto chamado " + name + ".");
        }
        if (!dir.mkdirs()) {
            throw new IOException("Não consegui criar " + dir);
        }
        writeText(new File(dir, t.fileName), t.code);
        return dir;
    }

    /**
     * Pasta do código: {@code src/}, ou a raiz do projeto se ela não existir
     * (comum em repositórios clonados).
     */
    public static File sourceDir(File project) {
        File src = new File(project, "src");
        return src.isDirectory() ? src : project;
    }

    /**
     * Cria uma classe a partir de um nome completo, como {@code util.Calculadora}
     * (classe {@code Calculadora} no pacote {@code util}).
     */
    public static File createClass(File project, String qualifiedName) throws IOException {
        String[] parts = qualifiedName.trim().split("\\.", -1);
        for (String part : parts) {
            if (!JAVA_IDENTIFIER.matcher(part).matches()) {
                throw new IOException("Nome inválido: " + qualifiedName);
            }
            checkNotReserved(part);
        }
        String className = parts[parts.length - 1];
        String pkg = String.join(".", Arrays.copyOf(parts, parts.length - 1));

        File dir = sourceDir(project);
        for (int i = 0; i < parts.length - 1; i++) {
            dir = new File(dir, parts[i]);
        }
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Não consegui criar " + dir);
        }
        File file = new File(dir, className + ".java");
        if (file.exists()) {
            throw new IOException(className + ".java já existe.");
        }
        StringBuilder code = new StringBuilder();
        if (!pkg.isEmpty()) {
            code.append("package ").append(pkg).append(";\n\n");
        }
        code.append("public class ").append(className).append(" {\n\n}\n");
        writeText(file, code.toString());
        return file;
    }

    private static void checkNotReserved(String part) throws IOException {
        if (JAVA_KEYWORDS.contains(part)) {
            throw new IOException("Nome reservado do Java: " + part);
        }
    }

    /**
     * Cria um arquivo a partir do que o usuário digitou, na pasta do código.
     *
     * @see #createFile(File, File, String)
     */
    public static File createFile(File project, String input) throws IOException {
        return createFile(project, sourceDir(project), input);
    }

    /**
     * Cria um arquivo a partir do que o usuário digitou: uma classe Java
     * ({@code Foo.java}, {@code util.Calculadora}) ou um arquivo de qualquer
     * linguagem conhecida ({@code main.py}, {@code dados.txt}).
     *
     * <p>Nomes qualificados ({@code util.Calculadora}) partem sempre da pasta do
     * código. Uma classe de nome simples, criada dentro da pasta do código,
     * recebe o pacote que o caminho da pasta indica. Os outros arquivos são
     * criados em {@code dir}.</p>
     */
    public static File createFile(File project, File dir, String input) throws IOException {
        String name = input == null ? "" : input.trim();
        if (name.isEmpty() || name.contains("/") || name.contains("\\")) {
            throw new IOException("Use só o nome do arquivo, sem barras.");
        }
        if (dir == null || !ProjectTree.isInside(project, dir)) {
            throw new IOException("A pasta está fora do projeto.");
        }
        if (name.endsWith(".java")) {
            return createClassIn(project, dir, name.substring(0, name.length() - ".java".length()));
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0) {
            if (hasJavaFiles(project)) {
                return createClassIn(project, dir, name);
            }
            throw new IOException("Coloque a extensão no nome, por exemplo utils.py.");
        }
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (Language.forFileName(name) == null && !TEXT_EXTENSIONS.contains(ext)
                && looksLikeQualifiedClass(project, name)) {
            return createClass(project, name);
        }
        if (!SAFE_FILE_NAME.matcher(name).matches()) {
            throw new IOException("Nome inválido: " + name);
        }
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Não consegui criar " + dir);
        }
        File file = new File(dir, name);
        if (file.exists()) {
            throw new IOException(name + " já existe.");
        }
        String content = "";
        if (Arrays.asList(Language.ENTRY_NAMES).contains(name)) {
            content = Language.forFileName(name).template();
        } else if (name.equals(Language.WEB.entryFileName())) {
            content = Language.WEB.template();
        } else if (ext.equals("sh")) {
            content = "#!/bin/sh\n\n";
        }
        writeText(file, content);
        return file;
    }

    /**
     * Cria uma classe de nome simples. Dentro da pasta do código, o pacote vem
     * do caminho da pasta; fora dela, a classe vai para a pasta do código.
     */
    private static File createClassIn(File project, File dir, String className)
            throws IOException {
        if (!JAVA_IDENTIFIER.matcher(className).matches()) {
            throw new IOException("Nome inválido: " + className);
        }
        checkNotReserved(className);
        File src = sourceDir(project);
        List<String> pkgParts = new ArrayList<>();
        File target = src;
        if (ProjectTree.isInside(src, dir)) {
            target = dir;
            String rel = src.getCanonicalFile().toPath().relativize(dir.getCanonicalFile().toPath())
                    .toString();
            if (!rel.isEmpty()) {
                for (String part : rel.split(java.util.regex.Pattern.quote(File.separator))) {
                    if (!JAVA_IDENTIFIER.matcher(part).matches() || JAVA_KEYWORDS.contains(part)) {
                        throw new IOException("Nome inválido para pacote Java: " + part);
                    }
                    pkgParts.add(part);
                }
            }
        }
        if (!target.isDirectory() && !target.mkdirs()) {
            throw new IOException("Não consegui criar " + target);
        }
        File file = new File(target, className + ".java");
        if (file.exists()) {
            throw new IOException(className + ".java já existe.");
        }
        StringBuilder code = new StringBuilder();
        if (!pkgParts.isEmpty()) {
            code.append("package ").append(String.join(".", pkgParts)).append(";\n\n");
        }
        code.append("public class ").append(className).append(" {\n\n}\n");
        writeText(file, code.toString());
        return file;
    }

    /** "util.Calculadora": projeto com Java e a última parte começa com maiúscula. */
    private static boolean looksLikeQualifiedClass(File project, String name) {
        String last = name.substring(name.lastIndexOf('.') + 1);
        return !last.isEmpty() && Character.isUpperCase(last.charAt(0)) && hasJavaFiles(project);
    }

    /** Pastas que não entram em árvores nem em buscas (ocultas e pesadas). */
    public static boolean isSkippedName(String name) {
        return name.startsWith(".") || name.equals("node_modules") || name.equals("__pycache__")
                || name.equals("venv");
    }

    /** Link simbólico: não se entra nele nem se apaga o que ele aponta. */
    public static boolean isSymlink(File file) {
        return Files.isSymbolicLink(file.toPath());
    }

    private static boolean hasJavaFiles(File project) {
        List<File> all = new ArrayList<>();
        listFiles(project, all);
        for (File f : all) {
            if (f.getName().endsWith(".java")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Lista os arquivos de uma pasta e das subpastas. Pula o que começa com
     * ponto, {@code node_modules}, {@code venv} e links simbólicos; para em 2000 arquivos.
     */
    public static void listFiles(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        Arrays.sort(children, (a, b) -> a.getName().compareTo(b.getName()));
        for (File child : children) {
            if (out.size() >= MAX_LISTED_FILES) {
                return;
            }
            String n = child.getName();
            if (isSkippedName(n)) {
                continue;
            }
            if (child.isDirectory()) {
                if (isSymlink(child)) {
                    continue;
                }
                listFiles(child, out);
            } else {
                out.add(child);
            }
        }
    }

    /** Diz se dá para abrir no editor: texto e até 1 MB. */
    public static boolean isEditableText(File file) throws IOException {
        if (file.length() > MAX_EDITABLE_BYTES) {
            return false;
        }
        try (InputStream in = new FileInputStream(file)) {
            byte[] head = new byte[8192];
            int n = in.read(head);
            for (int i = 0; i < n; i++) {
                if (head[i] == 0) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Cria um pacote (uma pasta dentro da pasta do código). */
    public static File createPackage(File project, String packageName) throws IOException {
        return createFolder(project, sourceDir(project), packageName);
    }

    /**
     * Cria uma pasta dentro de {@code parent}. O nome pode ter barras
     * ({@code src/main/java}): as pastas do meio também são criadas. Num
     * projeto Java, dentro da pasta do código, um nome com pontos é de
     * pacote ({@code a.b} vira pastas aninhadas).
     *
     * @return a última pasta do caminho
     */
    public static File createFolder(File project, File parent, String name) throws IOException {
        String input = name == null ? "" : name.trim();
        if (input.isEmpty()) {
            throw new IOException("Digite o nome da pasta.");
        }
        if (input.contains("\\")) {
            throw new IOException("Use / para separar as pastas, por exemplo src/main/java.");
        }
        if (parent == null || !ProjectTree.isInside(project, parent)) {
            throw new IOException("A pasta está fora do projeto.");
        }
        List<String> segments = new ArrayList<>();
        for (String part : input.split("/", -1)) {
            String p = part.trim();
            if (!p.isEmpty()) {
                segments.add(p);
            }
        }
        if (segments.isEmpty()) {
            throw new IOException("Digite o nome da pasta.");
        }
        File src = new File(project, "src");
        boolean javaProject = src.isDirectory() && hasJavaFiles(project);
        File dir = parent;
        for (String segment : segments) {
            if (javaProject && ProjectTree.isInside(src, dir)) {
                if (segment.contains(".")) {
                    for (String part : segment.split("\\.", -1)) {
                        if (!JAVA_IDENTIFIER.matcher(part).matches()) {
                            throw new IOException("Nome de pacote inválido: " + segment);
                        }
                        checkNotReserved(part);
                        dir = new File(dir, part);
                    }
                } else if (JAVA_IDENTIFIER.matcher(segment).matches()) {
                    checkNotReserved(segment);
                    dir = new File(dir, segment);
                } else if (SAFE_FILE_NAME.matcher(segment).matches()) {
                    // Pasta que não é pacote (ex.: dados-extra em resources).
                    dir = new File(dir, segment);
                } else {
                    throw new IOException("Nome de pacote inválido: " + segment);
                }
            } else {
                if (!SAFE_FILE_NAME.matcher(segment).matches()) {
                    throw new IOException("Nome inválido: " + segment);
                }
                dir = new File(dir, segment);
            }
        }
        if (dir.exists()) {
            throw new IOException(dir.getName() + " já existe.");
        }
        if (!dir.mkdirs()) {
            throw new IOException("Não consegui criar " + dir);
        }
        return dir;
    }

    /**
     * Descobre qual classe executar: a do arquivo aberto, se ela tiver
     * {@code main}; senão, a primeira classe do projeto que tiver.
     *
     * @return nome completo da classe, ou {@code null} se nenhuma tiver main
     */
    public static String findMainClass(File project, File preferred) throws IOException {
        File file = findMainFile(project, preferred);
        return file == null ? null : mainClassOf(file);
    }

    /** O arquivo Java com {@code main}: o preferido, se tiver, ou o primeiro do projeto. */
    public static File findMainFile(File project, File preferred) throws IOException {
        if (preferred != null && preferred.getName().endsWith(".java")
                && Language.JAVA.hasMain(readText(preferred))) {
            return preferred;
        }
        List<File> sources = new ArrayList<>();
        collectSources(sourceDir(project), sources);
        sources.sort((a, b) -> a.getPath().compareTo(b.getPath()));
        for (File file : sources) {
            // Testes (src/test) não são o programa: não entram na escolha.
            if (Runner.relativePath(project, file).startsWith("src/test/")) {
                continue;
            }
            if (Language.JAVA.hasMain(readText(file))) {
                return file;
            }
        }
        return null;
    }

    /** Nome completo (com pacote) da classe de um arquivo {@code .java}. */
    public static String mainClassOf(File javaFile) throws IOException {
        return qualifiedName(javaFile, readText(javaFile));
    }

    private static String qualifiedName(File file, String text) {
        String simple = file.getName().substring(0, file.getName().length() - ".java".length());
        Matcher m = PACKAGE_DECL.matcher(text);
        return m.find() ? m.group(1) + "." + simple : simple;
    }

    private static void collectSources(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (isSkippedName(child.getName())) {
                continue;
            }
            if (child.isDirectory()) {
                if (!isSymlink(child)) {
                    collectSources(child, out);
                }
            } else if (child.getName().endsWith(".java")) {
                out.add(child);
            }
        }
    }

    /** Tela virtual (decisão 018): display X :1, VNC na porta 5901, só local. */
    public static final int VNC_PORT = 5901;

    /**
     * Comando de shell que compila tudo de {@code src/} e executa a classe.
     * A saída da compilação vai para {@link Runner#buildDir}, fora do projeto.
     *
     * @param linuxProjectPath caminho do projeto dentro do Linux
     * @param maxMemoryMb      memória máxima do programa (decisão 009)
     * @param screenSize       tamanho da tela virtual ("LxA"), ou {@code null} para
     *                         programas sem janela
     */
    public static String buildRunCommand(File project, String linuxProjectPath, String mainClass,
                                         int maxMemoryMb, String screenSize) {
        String sources = new File(project, "src").isDirectory() ? "src" : ".";
        // Gradle ainda não é suportado: compila só o código principal (sem src/test).
        boolean gradle = Maven.isGradle(project) && new File(project, "src/main/java").isDirectory();
        if (gradle) {
            sources = "src/main/java";
        }
        StringBuilder cmd = new StringBuilder();
        if (screenSize != null) {
            cmd.append(Runner.screenSetup(screenSize));
        }
        cmd.append("cd ").append(Git.quote(linuxProjectPath)).append(" && ")
                .append("B=").append(Git.quote(Runner.buildDir(project))).append(" && ")
                .append("rm -rf \"$B\" && mkdir -p \"$B\" && ");
        if (gradle) {
            cmd.append("echo '> Gradle ainda não é suportado no Compilei. "
                    + "Compilando só src/main/java com javac (sem src/test).' && ");
        }
        cmd.append("CP=\"$B/classes\"; for j in lib/*.jar; do if [ -e \"$j\" ]; then CP=\"$CP:$j\"; fi; done && ")
                .append("find ").append(sources).append(" -name '*.java' -not -path './build/*' ")
                .append("| sed 's/.*/\"&\"/' > \"$B/fontes.txt\" && ")
                .append("echo '> Compilando...' && ")
                .append("javac -encoding UTF-8 -cp \"$CP\" -d \"$B/classes\" @\"$B/fontes.txt\" && ")
                .append("echo ").append(Git.quote("> Executando " + mainClass)).append(" && echo && ")
                .append("exec java -XX:+UseSerialGC -Xmx").append(maxMemoryMb).append("m ")
                .append("-cp \"$CP\" ").append(Git.quote(mainClass));
        return cmd.toString();
    }

    public static String readText(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            int off = 0;
            int n;
            while (off < data.length && (n = in.read(data, off, data.length - off)) != -1) {
                off += n;
            }
            return new String(data, 0, off, StandardCharsets.UTF_8);
        }
    }

    public static void writeText(File file, String text) throws IOException {
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * Renomeia um arquivo ou pacote. Num {@code .java}, também troca o nome da
     * classe declarada dentro dele, senão o javac reclama. Nos outros arquivos
     * vale qualquer nome simples.
     *
     * @return o arquivo com o nome novo
     */
    public static File rename(File project, File file, String newName) throws IOException {
        newName = newName.trim();
        if (newName.isEmpty() || newName.contains("/") || newName.contains("\\")) {
            throw new IOException("Nome inválido: " + newName);
        }
        boolean wasJava = file.isFile() && file.getName().endsWith(".java");
        if (wasJava && (!newName.contains(".")
                || (Language.forFileName(newName) == null
                && !TEXT_EXTENSIONS.contains(newName.substring(newName.lastIndexOf('.') + 1)
                .toLowerCase(Locale.ROOT))))) {
            // Foo.java renomeado para "util.Foo" continua sendo uma classe (e é recusado abaixo).
            newName = newName + ".java";
        }
        boolean java = file.isFile() && newName.endsWith(".java");
        if (java) {
            checkJavaName(newName.substring(0, newName.length() - ".java".length()), newName);
        } else {
            if (!SAFE_FILE_NAME.matcher(newName).matches()) {
                throw new IOException("Nome inválido: " + newName);
            }
            if (file.isDirectory() && hasJavaFiles(file)) {
                checkJavaName(newName, newName);
            }
        }
        File target = new File(file.getParentFile(), newName);
        if (target.exists()) {
            throw new IOException(newName + " já existe.");
        }
        String oldPkg = file.isDirectory() ? packageOf(project, file) : "";
        if (!file.renameTo(target)) {
            throw new IOException("Não consegui renomear " + file.getName());
        }
        if (target.isDirectory() && !oldPkg.isEmpty()) {
            int dot = oldPkg.lastIndexOf('.');
            String newPkg = (dot < 0 ? "" : oldPkg.substring(0, dot + 1)) + newName;
            updatePackageReferences(project, oldPkg, newPkg);
        }
        if (wasJava && java) {
            String oldClass = file.getName().substring(0, file.getName().length() - ".java".length());
            String base = newName.substring(0, newName.length() - ".java".length());
            String text = readText(target);
            String renamed = renameClassInCode(text, oldClass, base);
            if (!renamed.equals(text)) {
                writeText(target, renamed);
            }
            if (!oldClass.equals(base)) {
                List<File> sources = new ArrayList<>();
                collectSources(sourceDir(project), sources);
                for (File other : sources) {
                    if (other.equals(target)) {
                        continue;
                    }
                    String t = readText(other);
                    String r = renameClassInCode(t, oldClass, base);
                    if (!r.equals(t)) {
                        writeText(other, r);
                    }
                }
            }
        }
        return target;
    }

    private static void checkJavaName(String base, String shown) throws IOException {
        if (!JAVA_IDENTIFIER.matcher(base).matches()) {
            throw new IOException("Nome inválido: " + shown);
        }
        checkNotReserved(base);
    }

    /** Nome do pacote de uma pasta, pelo caminho a partir da pasta do código. */
    private static String packageOf(File project, File dir) {
        String root = sourceDir(project).getPath();
        String path = dir.getPath();
        if (!path.startsWith(root + File.separator)) {
            return "";
        }
        return path.substring(root.length() + 1).replace(File.separatorChar, '.');
    }

    /**
     * Depois de renomear um pacote, corrige as linhas {@code package} e
     * {@code import} de todo o código do projeto.
     */
    private static void updatePackageReferences(File project, String oldPkg, String newPkg)
            throws IOException {
        List<File> sources = new ArrayList<>();
        collectSources(sourceDir(project), sources);
        Pattern ref = Pattern.compile(
                "^([ \\t]*(?:package|import)\\s+(?:static\\s+)?)" + Pattern.quote(oldPkg)
                        + "(?=[.;\\s])", Pattern.MULTILINE);
        for (File file : sources) {
            String text = readText(file);
            String fixed = ref.matcher(text).replaceAll("$1" + Matcher.quoteReplacement(newPkg));
            if (!fixed.equals(text)) {
                writeText(file, fixed);
            }
        }
    }

    /**
     * Troca o nome de uma classe em todo o código: declaração, construtores e
     * usos. Cuidado: troca também em comentários e textos entre aspas.
     */
    public static String renameClassInCode(String code, String oldName, String newName) {
        return code.replaceAll("(?<![\\w$])" + Pattern.quote(oldName) + "(?![\\w$])",
                Matcher.quoteReplacement(newName));
    }

    /** Diz se o projeto usa janelas (Swing ou AWT) e precisa da tela virtual. */
    public static boolean usesGui(File project) throws IOException {
        List<File> sources = new ArrayList<>();
        collectSources(sourceDir(project), sources);
        for (File file : sources) {
            String text = readText(file);
            if (text.contains("javax.swing") || text.contains("java.awt")) {
                return true;
            }
        }
        return false;
    }

    /** Apaga um arquivo ou uma pasta inteira. Link simbólico: apaga só o link. */
    public static void delete(File file) {
        File[] children = file.isDirectory() && !isSymlink(file) ? file.listFiles() : null;
        if (children != null) {
            for (File child : children) {
                delete(child);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
