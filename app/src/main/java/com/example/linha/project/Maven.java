package com.example.linha.project;

import com.example.linha.linux.ProotEnvironment;

import java.io.File;
import java.io.IOException;

/**
 * Projetos com Maven ({@code pom.xml} na raiz): detecção, modelo de projeto
 * novo e o comando que baixa as dependências, compila e executa. Gradle só é
 * detectado, ainda não é suportado. Sem dependência do Android.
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

    /**
     * Comando de shell: instala o Maven na primeira vez, baixa as dependências,
     * compila e executa a classe. O classpath das dependências vai para
     * {@code cp.txt} na pasta de compilação ({@link Runner#buildDir}).
     */
    public static String buildRunCommand(File project, String linuxProjectPath, String mainClass,
                                         int maxMemoryMb, String screenSize) {
        StringBuilder cmd = new StringBuilder(Language.mavenInstallSnippet());
        if (screenSize != null) {
            cmd.append(Runner.screenSetup(screenSize));
        }
        cmd.append("cd ").append(Git.quote(linuxProjectPath)).append(" && ")
                .append("B=").append(Git.quote(Runner.buildDir(project))).append(" && ")
                .append("rm -rf \"$B\" && mkdir -p \"$B\" && ")
                .append("export MAVEN_OPTS='-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xmx")
                .append(Math.max(maxMemoryMb, 512)).append("m' && ")
                .append("echo '> Baixando dependências do Maven (a primeira vez demora)...' && ")
                .append("{ mvn -B -q -DskipTests compile dependency:build-classpath "
                        + "-Dmdep.outputFile=\"$B/cp.txt\" || exit 1; }; ")
                .append("CP=target/classes; ")
                .append("if [ -s \"$B/cp.txt\" ]; then CP=\"$CP:$(cat \"$B/cp.txt\")\"; fi; ")
                .append("for j in lib/*.jar; do if [ -e \"$j\" ]; then CP=\"$CP:$j\"; fi; done; ")
                .append("echo ").append(Git.quote("> Executando " + mainClass)).append(" && echo && ")
                .append("exec java -XX:+UseSerialGC -Xmx").append(maxMemoryMb).append("m ")
                .append("-cp \"$CP\" ").append(Git.quote(mainClass));
        return cmd.toString();
    }

    /** Pacote do JDK que o Maven usa (o mesmo do app). */
    static String jdkPackage() {
        return ProotEnvironment.JDK_PACKAGE;
    }
}
