package com.example.linha.project;

import com.example.linha.linux.ProotEnvironment;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Projetos com Maven ({@code pom.xml} na raiz ou numa subpasta): detecção do
 * módulo, versão do Java que o pom pede, modelos de projeto novo e o comando
 * que baixa as dependências, compila e executa. Gradle só é detectado, ainda
 * não é suportado. Sem dependência do Android.
 */
public final class Maven {

    /** Versão do Java do JDK instalado no Linux do app (openjdk17-jdk). */
    public static final String JAVA_VERSION = "17";

    private Maven() {
    }

    /** Tem {@code pom.xml} na raiz. */
    public static boolean isMaven(File project) {
        return project != null && new File(project, "pom.xml").isFile();
    }

    /** Tem {@code build.gradle} (ou .kts) na raiz e não é Maven. */
    public static boolean isGradle(File project) {
        return project != null && !isMaven(project)
                && (new File(project, "build.gradle").isFile()
                || new File(project, "build.gradle.kts").isFile());
    }

    /** {@code pom.xml} mínimo do modelo "Java com Maven". */
    public static String pomTemplate(String artifactId) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<project xmlns=\"http://maven.apache.org/POM/4.0.0\"\n"
                + "         xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"\n"
                + "         xsi:schemaLocation=\"http://maven.apache.org/POM/4.0.0 "
                + "http://maven.apache.org/xsd/maven-4.0.0.xsd\">\n"
                + "  <modelVersion>4.0.0</modelVersion>\n\n"
                + "  <groupId>com.exemplo</groupId>\n"
                + "  <artifactId>" + artifactId + "</artifactId>\n"
                + "  <version>1.0</version>\n"
                + "  <packaging>jar</packaging>\n\n"
                + "  <properties>\n"
                + "    <maven.compiler.release>" + JAVA_VERSION + "</maven.compiler.release>\n"
                + "    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>\n"
                + "  </properties>\n\n"
                + "  <!-- Para usar uma biblioteca, acrescente aqui:\n"
                + "  <dependencies>\n"
                + "    <dependency>\n"
                + "      <groupId>com.google.code.gson</groupId>\n"
                + "      <artifactId>gson</artifactId>\n"
                + "      <version>2.11.0</version>\n"
                + "    </dependency>\n"
                + "  </dependencies>\n"
                + "  -->\n"
                + "</project>\n";
    }

    /** Classe de exemplo do modelo. */
    public static String mainTemplate() {
        return "package com.exemplo;\n\n"
                + "public class Main {\n\n"
                + "    public static void main(String[] args) {\n"
                + "        System.out.println(\"Olá, Maven!\");\n"
                + "    }\n"
                + "}\n";
    }

    /** Cria o projeto "Java com Maven": {@code pom.xml} e {@code src/main/java/com/exemplo/Main.java}. */
    public static File create(File projectsDir, String name) throws IOException {
        if (!Projects.isValidProjectName(name)) {
            throw new IOException("Use só letras, números, - e _ (sem espaços).");
        }
        File dir = new File(projectsDir, name);
        if (dir.exists()) {
            throw new IOException("Já existe um projeto chamado " + name + ".");
        }
        File src = new File(dir, "src/main/java/com/exemplo");
        if (!src.mkdirs()) {
            throw new IOException("Não consegui criar " + src);
        }
        Projects.writeText(new File(dir, "pom.xml"), pomTemplate(name));
        Projects.writeText(new File(src, "Main.java"), mainTemplate());
        return dir;
    }


    // ------------------------------------------------------------------
    // Modelo "Spring Boot (web)"
    // ------------------------------------------------------------------

    /** Versão do Spring Boot do modelo (3.x roda com o Java 17 que já vem instalado). */
    public static final String SPRING_BOOT_VERSION = "3.5.16";

    /** {@code pom.xml} do modelo "Spring Boot (web)". */
    public static String springPomTemplate(String artifactId) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<project xmlns=\"http://maven.apache.org/POM/4.0.0\"\n"
                + "         xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"\n"
                + "         xsi:schemaLocation=\"http://maven.apache.org/POM/4.0.0 "
                + "http://maven.apache.org/xsd/maven-4.0.0.xsd\">\n"
                + "  <modelVersion>4.0.0</modelVersion>\n\n"
                + "  <parent>\n"
                + "    <groupId>org.springframework.boot</groupId>\n"
                + "    <artifactId>spring-boot-starter-parent</artifactId>\n"
                + "    <version>" + SPRING_BOOT_VERSION + "</version>\n"
                + "    <relativePath/>\n"
                + "  </parent>\n\n"
                + "  <groupId>com.exemplo</groupId>\n"
                + "  <artifactId>" + artifactId + "</artifactId>\n"
                + "  <version>1.0</version>\n"
                + "  <name>" + artifactId + "</name>\n\n"
                + "  <properties>\n"
                + "    <java.version>" + JAVA_VERSION + "</java.version>\n"
                + "  </properties>\n\n"
                + "  <dependencies>\n"
                + "    <dependency>\n"
                + "      <groupId>org.springframework.boot</groupId>\n"
                + "      <artifactId>spring-boot-starter-web</artifactId>\n"
                + "    </dependency>\n"
                + "  </dependencies>\n"
                + "</project>\n";
    }

    /** Classe principal do modelo Spring Boot. */
    public static String springApplicationTemplate() {
        return "package com.exemplo;\n\n"
                + "import org.springframework.boot.SpringApplication;\n"
                + "import org.springframework.boot.autoconfigure.SpringBootApplication;\n\n"
                + "@SpringBootApplication\n"
                + "public class Aplicacao {\n\n"
                + "    public static void main(String[] args) {\n"
                + "        SpringApplication.run(Aplicacao.class, args);\n"
                + "    }\n"
                + "}\n";
    }

    /** Controlador de exemplo: GET / devolve uma frase. */
    public static String springControllerTemplate() {
        return "package com.exemplo;\n\n"
                + "import org.springframework.web.bind.annotation.GetMapping;\n"
                + "import org.springframework.web.bind.annotation.RestController;\n\n"
                + "@RestController\n"
                + "public class OlaController {\n\n"
                + "    @GetMapping(\"/\")\n"
                + "    public String ola() {\n"
                + "        return \"Olá do Spring Boot no Compilei!\";\n"
                + "    }\n"
                + "}\n";
    }

    /** {@code application.properties} do modelo. */
    public static String springPropertiesTemplate() {
        return "server.port=8080\n"
                + "spring.main.banner-mode=console\n";
    }

    /**
     * Cria o projeto "Spring Boot (web)": {@code pom.xml}, a classe com
     * {@code @SpringBootApplication}, um {@code @RestController} e o
     * {@code application.properties}.
     */
    public static File createSpringBoot(File projectsDir, String name) throws IOException {
        if (!Projects.isValidProjectName(name)) {
            throw new IOException("Use só letras, números, - e _ (sem espaços).");
        }
        File dir = new File(projectsDir, name);
        if (dir.exists()) {
            throw new IOException("Já existe um projeto chamado " + name + ".");
        }
        File src = new File(dir, "src/main/java/com/exemplo");
        File res = new File(dir, "src/main/resources");
        if (!src.mkdirs() || !res.mkdirs()) {
            throw new IOException("Não consegui criar " + src);
        }
        Projects.writeText(new File(dir, "pom.xml"), springPomTemplate(name));
        Projects.writeText(new File(src, "Aplicacao.java"), springApplicationTemplate());
        Projects.writeText(new File(src, "OlaController.java"), springControllerTemplate());
        Projects.writeText(new File(res, "application.properties"), springPropertiesTemplate());
        return dir;
    }

    // ------------------------------------------------------------------
    // Leitura do pom.xml (sem parser XML completo)
    // ------------------------------------------------------------------

    /** JDKs do Alpine que o app sabe instalar, do menor para o maior. */
    static final int[] JDKS = {17, 21, 25};

    private static final Pattern SPRING_APPLICATION =
            Pattern.compile("@(?:[A-Za-z0-9_]+\\.)*SpringBootApplication\\b");
    private static final Pattern XML_COMMENT = Pattern.compile("(?s)<!--.*?-->");
    private static final Pattern PROPERTIES_BLOCK = Pattern.compile("(?s)<properties>(.*?)</properties>");
    private static final Pattern PROPERTY = Pattern.compile("<([A-Za-z0-9_.\\-]+)>\\s*([^<]*?)\\s*</\\1>");
    private static final Pattern MODULES_BLOCK = Pattern.compile("(?s)<modules>(.*?)</modules>");
    private static final Pattern MODULE = Pattern.compile("<module>\\s*([^<]+?)\\s*</module>");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)\\}");
    private static final Pattern JAVA_NUMBER = Pattern.compile("^(?:1\\.)?(\\d{1,2})(?:[.\\-+_].*)?$");

    /** Tira os comentários {@code <!-- -->} do XML. */
    static String stripXmlComments(String xml) {
        return XML_COMMENT.matcher(xml == null ? "" : xml).replaceAll(" ");
    }

    /**
     * Versão do Java que o pom pede, ou 0 se não disser. Olha as propriedades
     * {@code maven.compiler.release}, {@code java.version},
     * {@code maven.compiler.source} e {@code maven.compiler.target} e também
     * {@code <release>}, {@code <source>} e {@code <target>} do
     * maven-compiler-plugin; vale a maior. Sem nada disso, um pom com o parent
     * {@code spring-boot-starter-parent} vale 17. {@code 1.8} vale 8.
     */
    public static int requiredJava(String pomXml) {
        String xml = stripXmlComments(pomXml);
        Map<String, String> props = new HashMap<>();
        Matcher blocks = PROPERTIES_BLOCK.matcher(xml);
        while (blocks.find()) {
            Matcher p = PROPERTY.matcher(blocks.group(1));
            while (p.find()) {
                props.put(p.group(1), p.group(2));
            }
        }
        int max = 0;
        for (String key : new String[]{"maven.compiler.release", "java.version",
                "maven.compiler.source", "maven.compiler.target"}) {
            max = Math.max(max, javaNumber(resolve(props.get(key), props)));
        }
        int from = 0;
        while (true) {
            int at = xml.indexOf("<artifactId>maven-compiler-plugin</artifactId>", from);
            if (at < 0) {
                break;
            }
            int start = Math.max(0, xml.lastIndexOf("<plugin>", at));
            int end = xml.indexOf("</plugin>", at);
            String block = xml.substring(start, end < 0 ? xml.length() : end);
            for (String tag : new String[]{"release", "source", "target"}) {
                Matcher m = Pattern.compile("<" + tag + ">\\s*([^<]*?)\\s*</" + tag + ">").matcher(block);
                if (m.find()) {
                    max = Math.max(max, javaNumber(resolve(m.group(1), props)));
                }
            }
            from = at + 1;
        }
        if (max == 0 && xml.contains("<artifactId>spring-boot-starter-parent</artifactId>")) {
            max = 17;
        }
        return max;
    }

    private static String resolve(String value, Map<String, String> props) {
        String v = value;
        for (int i = 0; v != null && i < 5 && v.contains("${"); i++) {
            Matcher m = PLACEHOLDER.matcher(v);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                String r = props.get(m.group(1));
                m.appendReplacement(sb, Matcher.quoteReplacement(r == null ? m.group() : r));
            }
            m.appendTail(sb);
            v = sb.toString();
        }
        return v;
    }

    private static int javaNumber(String text) {
        if (text == null) {
            return 0;
        }
        Matcher m = JAVA_NUMBER.matcher(text.trim());
        return m.matches() ? Integer.parseInt(m.group(1)) : 0;
    }

    /**
     * Menor JDK instalável (17, 21 ou 25) que atende {@code required}; 17 quando
     * o pom pede menos ou nada; 0 se nenhum JDK do Alpine é suficiente.
     */
    public static int jdkFor(int required) {
        for (int jdk : JDKS) {
            if (jdk >= required) {
                return jdk;
            }
        }
        return 0;
    }

    /** {@code JAVA_HOME} do JDK instalado pelo pacote {@code openjdk<N>-jdk} do Alpine. */
    static String javaHome(int jdk) {
        return "/usr/lib/jvm/java-" + jdk + "-openjdk";
    }

    /** O pom usa Spring Boot (parent, BOM, starters ou plugin). */
    public static boolean isSpringBoot(String pomXml) {
        return stripXmlComments(pomXml).contains("org.springframework.boot");
    }

    /** O código Java tem a anotação {@code @SpringBootApplication} (fora de comentários). */
    public static boolean hasSpringBootApplication(String javaCode) {
        return SPRING_APPLICATION.matcher(Language.stripComments(javaCode)).find();
    }

    /** Pastas que a busca por {@code pom.xml} não atravessa. */
    private static boolean skipDir(String name) {
        return name.startsWith(".") || name.equals("target") || name.equals("node_modules")
                || name.equals("build");
    }

    /** Caminhos dos {@code <module>} do pom, sem comentários. */
    static List<String> modulesOf(String pomXml) {
        List<String> out = new ArrayList<>();
        Matcher blocks = MODULES_BLOCK.matcher(stripXmlComments(pomXml));
        while (blocks.find()) {
            Matcher m = MODULE.matcher(blocks.group(1));
            while (m.find()) {
                out.add(m.group(1));
            }
        }
        return out;
    }

    /** Pasta de um {@code <module>} (aceita "x" e "x/pom.xml"). */
    private static File moduleDirOf(File parentDir, String entry) {
        File f = new File(parentDir, entry);
        if (entry.endsWith(".xml")) {
            f = f.getParentFile();
        }
        return f.toPath().normalize().toFile();
    }

    private static String readPom(File dir) {
        try {
            return Projects.readText(new File(dir, "pom.xml"));
        } catch (IOException e) {
            return "";
        }
    }

    /** Onde rodar o Maven e qual módulo executar. */
    public static final class Module {
        /** Pasta do módulo (a do {@code pom.xml} mais próximo do arquivo). */
        public final File dir;
        /** Pasta de onde o {@code mvn} roda: o pom de cima (multi-módulo) ou o próprio módulo. */
        public final File runDir;
        /** Caminho do módulo a partir de {@code runDir} para {@code -pl}; {@code null} se for o mesmo. */
        public final String pl;

        Module(File dir, File runDir, String pl) {
            this.dir = dir;
            this.runDir = runDir;
            this.pl = pl;
        }
    }

    /** Módulo Maven da pasta do projeto (o pom na raiz), ou {@code null}. */
    public static Module rootModule(File project) {
        return isMaven(project) ? findModule(project, project) : null;
    }

    /**
     * Módulo Maven de um arquivo ou pasta: a pasta mais próxima, subindo até a
     * raiz do projeto, que tem {@code pom.xml}. Se um pom mais acima lista esse
     * módulo em {@code <modules>}, o Maven roda a partir dele (o mais alto
     * vale) com {@code -pl <módulo> -am}.
     *
     * @return o módulo, ou {@code null} se não há pom no caminho
     */
    public static Module findModule(File project, File from) {
        if (project == null || from == null) {
            return null;
        }
        File root = project.toPath().toAbsolutePath().normalize().toFile();
        File d = from.toPath().toAbsolutePath().normalize().toFile();
        if (d.isFile()) {
            d = d.getParentFile();
        }
        if (d == null || !d.toPath().startsWith(root.toPath())) {
            return null;
        }
        File moduleDir = null;
        for (File c = d; c != null && c.toPath().startsWith(root.toPath()); c = c.getParentFile()) {
            if (new File(c, "pom.xml").isFile()) {
                moduleDir = c;
                break;
            }
        }
        if (moduleDir == null) {
            return null;
        }
        File top = null;
        for (File c = moduleDir.getParentFile(); c != null && c.toPath().startsWith(root.toPath());
             c = c.getParentFile()) {
            if (!new File(c, "pom.xml").isFile()) {
                continue;
            }
            for (String entry : modulesOf(readPom(c))) {
                if (moduleDir.toPath().startsWith(moduleDirOf(c, entry).toPath())) {
                    top = c;
                    break;
                }
            }
        }
        if (top == null) {
            return new Module(moduleDir, moduleDir, null);
        }
        return new Module(moduleDir, top,
                top.toPath().relativize(moduleDir.toPath()).toString().replace(File.separatorChar, '/'));
    }

    /**
     * Pastas com {@code pom.xml} até 3 níveis abaixo da raiz (só as do nível mais
     * raso que tiver alguma), em ordem alfabética. Pula {@code .git},
     * {@code target}, {@code node_modules} e {@code build}.
     */
    public static List<File> findPomDirsBelow(File project) {
        List<File> level = new ArrayList<>();
        level.add(project);
        for (int depth = 1; depth <= 3; depth++) {
            List<File> next = new ArrayList<>();
            for (File dir : level) {
                File[] kids = dir.listFiles(f -> f.isDirectory() && !skipDir(f.getName())
                        && !Projects.isSymlink(f));
                if (kids != null) {
                    next.addAll(Arrays.asList(kids));
                }
            }
            next.sort((a, b) -> a.getPath().compareTo(b.getPath()));
            List<File> found = new ArrayList<>();
            for (File f : next) {
                if (new File(f, "pom.xml").isFile()) {
                    found.add(f);
                }
            }
            if (!found.isEmpty()) {
                return found;
            }
            level = next;
        }
        return new ArrayList<>();
    }

    /** O arquivo está em {@code src/test} de algum módulo. */
    static boolean isTestSource(File project, File f) {
        return ("/" + Runner.relativePath(project, f)).contains("/src/test/");
    }

    /** Classe com {@code main} achada num módulo Maven. */
    public static final class MainFound {
        public final File file;
        public final boolean spring;

        MainFound(File file, boolean spring) {
            this.file = file;
            this.spring = spring;
        }
    }

    /**
     * Procura a classe principal em {@code src/main/java} do módulo e dos módulos
     * filhos ({@code <modules>}). A anotada com {@code @SpringBootApplication}
     * vence; senão, a primeira com {@code main}. Nunca olha {@code src/test}.
     */
    public static MainFound findMain(File project, File moduleDir) throws IOException {
        List<File> dirs = new ArrayList<>();
        collectModules(moduleDir, dirs, 0);
        MainFound plain = null;
        for (File dir : dirs) {
            List<File> sources = new ArrayList<>();
            collectJava(new File(dir, "src/main/java"), sources);
            sources.sort((a, b) -> a.getPath().compareTo(b.getPath()));
            for (File f : sources) {
                if (isTestSource(project, f)) {
                    continue;
                }
                String text = Projects.readText(f);
                if (!Language.JAVA.hasMain(text)) {
                    continue;
                }
                if (hasSpringBootApplication(text)) {
                    return new MainFound(f, true);
                }
                if (plain == null) {
                    plain = new MainFound(f, false);
                }
            }
        }
        return plain;
    }

    private static void collectModules(File dir, List<File> out, int depth) {
        out.add(dir);
        if (depth >= 4) {
            return;
        }
        for (String entry : modulesOf(readPom(dir))) {
            File sub = moduleDirOf(dir, entry);
            if (new File(sub, "pom.xml").isFile() && !out.contains(sub)) {
                collectModules(sub, out, depth + 1);
            }
        }
    }

    private static void collectJava(File dir, List<File> out) {
        File[] kids = dir.listFiles();
        if (kids == null) {
            return;
        }
        for (File k : kids) {
            if (Projects.isSkippedName(k.getName())) {
                continue;
            }
            if (k.isDirectory()) {
                if (!Projects.isSymlink(k)) {
                    collectJava(k, out);
                }
            } else if (k.getName().endsWith(".java")) {
                out.add(k);
            }
        }
    }

    // ------------------------------------------------------------------
    // Comando de shell
    // ------------------------------------------------------------------

    /**
     * Filtro da saída do Maven: deixa passar só {@code [ERROR]} e
     * {@code [WARNING]} (menos o rodapé de ajuda) e troca cada jar baixado por
     * uma linha curta. A primeira lista de erros de compilação (sem detalhes) é
     * descartada: a do "Failed to execute" repete os mesmos erros com o detalhe,
     * e assim cada erro aparece (e é contado) uma vez. É um laço do próprio shell: o {@code echo} sai na hora,
     * sem o buffer que o sed ou o grep teriam num pipe.
     */
    static final String MVN_FILTER =
            "while IFS= read -r l; do case \"$l\" in "
                    + "\"[ERROR] [Help\"*|\"[ERROR] To see the full\"*|\"[ERROR] Re-run Maven\"*"
                    + "|\"[ERROR] For more information\"*|\"[ERROR] ->\"*|\"[ERROR] \"|\"[ERROR]\") ;; "
                    + "\"[ERROR] COMPILATION ERROR\"*) k=1 ;; "
                    + "\"[ERROR] Failed to execute\"*) k=0; printf '%s\\n' \"$l\" ;; "
                    + "\"[ERROR]\"*|\"[WARNING]\"*) [ \"$k\" = 1 ] || printf '%s\\n' \"$l\" ;; "
                    + "\"[INFO] Downloaded from \"*\".jar (\"*) "
                    + "n=${l% (*}; n=${n##*/}; printf '  baixado: %s\\n' \"$n\" ;; "
                    + "\"[INFO] Compiling \"*) n=${l#*Compiling }; n=${n%% source*}; "
                    + "printf '> Compilando %s arquivo(s)...\\n' \"$n\" ;; "
                    + "esac; done";

    /**
     * Comando de shell para um projeto com {@code pom.xml} na raiz. Veja
     * {@link #buildRunCommand(File, String, Module, String, boolean, int, String)}.
     */
    public static String buildRunCommand(File project, String linuxProjectPath, String mainClass,
                                         int maxMemoryMb, String screenSize) throws IOException {
        return buildRunCommand(project, linuxProjectPath, findModule(project, project), mainClass,
                false, maxMemoryMb, screenSize);
    }

    /**
     * Comando de shell: instala o Maven (e o JDK que o pom pede) na primeira
     * vez, baixa as dependências, compila e executa a classe a partir da pasta
     * do módulo. O classpath de execução (escopos compile e runtime) vai para
     * {@code cp.txt} na pasta de compilação ({@link Runner#buildDir}).
     *
     * @param module       módulo e pasta de onde o Maven roda
     * @param springEntry  a classe principal tem {@code @SpringBootApplication}
     * @param maxMemoryMb  memória do programa; no Spring Boot, no mínimo 512
     */
    public static String buildRunCommand(File project, String linuxProjectPath, Module module,
                                         String mainClass, boolean springEntry, int maxMemoryMb,
                                         String screenSize) throws IOException {
        String modulePom = readPom(module.dir);
        String topPom = module.runDir.equals(module.dir) ? "" : readPom(module.runDir);
        int need = Math.max(requiredJava(modulePom), requiredJava(topPom));
        int jdk = jdkFor(need);
        if (jdk == 0) {
            return "echo " + Git.quote("> Este projeto exige o Java " + need + ", mas o Linux do Compilei só "
                    + "tem JDK até o " + JDKS[JDKS.length - 1] + ". Diminua o java.version do pom.xml "
                    + "para " + JDKS[JDKS.length - 1] + " ou menos.") + "; exit 1";
        }
        boolean spring = springEntry || isSpringBoot(modulePom) || isSpringBoot(topPom);
        int runMemory = spring ? Math.max(maxMemoryMb, 512) : maxMemoryMb;

        String moduleLinux = linuxPath(project, linuxProjectPath, module.dir);
        String runLinux = linuxPath(project, linuxProjectPath, module.runDir);
        String home = javaHome(jdk);

        StringBuilder cmd = new StringBuilder(Language.mavenInstallSnippet(jdk));
        if (screenSize != null) {
            cmd.append(Runner.screenSetup(screenSize));
        }
        cmd.append("cd ").append(Git.quote(runLinux)).append(" && ")
                .append("B=").append(Git.quote(Runner.buildDir(project))).append(" && ")
                .append("rm -rf \"$B\" && mkdir -p \"$B\" && ")
                .append("export JAVA_HOME=").append(home).append(" && ")
                .append("export PATH=\"$JAVA_HOME/bin:$PATH\" && ")
                .append("export MAVEN_OPTS='-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xmx")
                .append(Math.max(maxMemoryMb, 512)).append("m' && ");
        if (jdk != Integer.parseInt(JAVA_VERSION)) {
            cmd.append("echo ").append(Git.quote("> Usando o JDK " + jdk + " (o pom.xml pede Java "
                    + need + ").")).append(" && ");
        }
        cmd.append("echo '> Baixando dependências do Maven (a primeira vez demora)...' && ")
                .append("set -o pipefail && ")
                .append("mvn -B -DskipTests -Dstyle.color=never");
        if (module.pl != null) {
            cmd.append(" -pl ").append(Git.quote(module.pl)).append(" -am");
        }
        cmd.append(" compile dependency:build-classpath -Dmdep.includeScope=runtime ")
                .append("-Dmdep.outputFile=\"$B/cp.txt\" 2>&1 | ").append(MVN_FILTER)
                .append(" || { echo; echo '> O Maven não conseguiu compilar. Veja os erros acima.'; exit 1; }; ")
                .append("cd ").append(Git.quote(moduleLinux)).append(" || exit 1; ")
                .append("CP=target/classes; ")
                .append("if [ -s \"$B/cp.txt\" ]; then CP=\"$CP:$(cat \"$B/cp.txt\")\"; fi; ")
                .append("for j in lib/*.jar; do if [ -e \"$j\" ]; then CP=\"$CP:$j\"; fi; done; ")
                .append("echo ").append(Git.quote("> Executando " + mainClass)).append(" && echo && ")
                .append("exec java -XX:+UseSerialGC ");
        if (spring) {
            cmd.append("-XX:TieredStopAtLevel=1 -Dspring.output.ansi.enabled=never ");
        }
        cmd.append("-Xmx").append(runMemory).append("m ")
                .append("-cp \"$CP\" ").append(Git.quote(mainClass));
        return cmd.toString();
    }

    private static String linuxPath(File project, String linuxProjectPath, File dir) {
        String rel = Runner.relativePath(project.getAbsoluteFile(), dir.getAbsoluteFile());
        return rel.isEmpty() ? linuxProjectPath : linuxProjectPath + "/" + rel;
    }

    /** Pacote do JDK que o Maven usa (o mesmo do app). */
    static String jdkPackage() {
        return ProotEnvironment.JDK_PACKAGE;
    }
}
