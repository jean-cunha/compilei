package com.example.linha.project;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Banco de dados local: comandos do MariaDB e do SQLite que rodam no Linux do
 * app, divisão do SQL em comandos e leitura da saída. Sem Android, para testar.
 */
public final class Database {

    public static final String SOCKET = "/run/mysqld/mysqld.sock";
    public static final int PORT = 3306;
    public static final String APP_USER = "app";
    public static final String APP_PASSWORD = "app";
    public static final String DEFAULT_DB = "teste";
    /** Gravado pelo Android em rootfs/tmp/compilei/. */
    public static final String SCRIPT_IN_LINUX = "/tmp/compilei/consulta.sql";

    static final String SEP_COLUMN = "compilei_sep";
    static final String SEP_VALUE = "--compilei--";
    static final String AFFECTED = "compilei_afetadas";

    private static final int MAX_ROWS = 500;
    private static final int MAX_HISTORY = 30;
    private static final String HISTORY_SEP = "\u0001";
    private static final Set<String> QUERY_WORDS = new HashSet<>(Arrays.asList(
            "SELECT", "SHOW", "DESCRIBE", "DESC", "EXPLAIN", "WITH", "PRAGMA", "VALUES"));

    private Database() {
    }

    /** Resultado de um comando SQL. */
    public static final class Result {
        public List<String> columns = new ArrayList<>();
        public List<List<String>> rows = new ArrayList<>();
        public String error;
        public long affected = -1;
        public boolean truncated;
    }

    // ------------------------------------------------------------ comandos do Linux

    /** Instala o MariaDB e o SQLite na primeira vez. */
    public static String installCommand() {
        return install("command -v mariadbd && command -v sqlite3", "mariadb mariadb-client sqlite",
                "/tmp/apk-db.log", "> Instalando o MariaDB e o SQLite (só na primeira vez, cerca de 30 MB)...");
    }

    /** Mesmo esquema do instalador das linguagens: instala, tenta apk fix e mostra o erro. */
    private static String install(String check, String pkgs, String log, String message) {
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

    /** Liga o servidor (fica rodando). Cria o banco na primeira vez. */
    public static String startServerCommand() {
        return installCommand()
                + "mkdir -p /run/mysqld /var/lib/mysql && "
                + "if [ ! -d /var/lib/mysql/mysql ]; then "
                + "echo '> Criando o banco (só na primeira vez)...'; "
                + "mariadb-install-db --user=root --datadir=/var/lib/mysql --skip-test-db "
                + "> /tmp/mariadb-init.log 2>&1 || { cat /tmp/mariadb-init.log; exit 1; }; fi; "
                + "echo '> Ligando o MariaDB...'; "
                + "exec mariadbd --user=root --datadir=/var/lib/mysql --socket=" + SOCKET
                + " --bind-address=127.0.0.1 --port=" + PORT + " --skip-name-resolve"
                + " --innodb-buffer-pool-size=32M --performance-schema=OFF";
    }

    public static String pingCommand() {
        return "mariadb-admin --socket=" + SOCKET + " -u root ping";
    }

    /** Cria o usuário app, dá permissão e cria o banco de teste. */
    public static String setupUsersSql() {
        return "CREATE USER IF NOT EXISTS 'app'@'localhost' IDENTIFIED BY 'app'; "
                + "CREATE USER IF NOT EXISTS 'app'@'127.0.0.1' IDENTIFIED BY 'app'; "
                + "GRANT ALL PRIVILEGES ON *.* TO 'app'@'localhost' WITH GRANT OPTION; "
                + "GRANT ALL PRIVILEGES ON *.* TO 'app'@'127.0.0.1' WITH GRANT OPTION; "
                + "CREATE DATABASE IF NOT EXISTS teste; "
                + "FLUSH PRIVILEGES;";
    }

    public static String stopCommand() {
        return "mariadb-admin --socket=" + SOCKET + " -u root shutdown";
    }

    /** Roda o script gravado em {@link #SCRIPT_IN_LINUX} no MariaDB. */
    public static String mariaDbCommand(String database) {
        return "mariadb --socket=" + SOCKET + " -u root --batch --column-names"
                + " --default-character-set=utf8mb4"
                + (database != null && !database.isEmpty() ? " --database=" + Git.quote(database) : "")
                + " < " + SCRIPT_IN_LINUX;
    }

    /** Roda o script gravado em {@link #SCRIPT_IN_LINUX} num arquivo SQLite. */
    public static String sqliteCommand(String linuxDbFile) {
        return "sqlite3 -batch " + Git.quote(linuxDbFile) + " < " + SCRIPT_IN_LINUX;
    }

    // ------------------------------------------------------------ SQL

    /**
     * Divide o texto em comandos pelo ponto e vírgula. Respeita textos entre
     * aspas e remove os comentários ({@code --}, {@code #} e barra-asterisco).
     */
    public static List<String> splitStatements(String sql) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int n = sql.length();
        int i = 0;
        while (i < n) {
            char c = sql.charAt(i);
            if (c == '\'' || c == '"' || c == '`') {
                int j = i + 1;
                while (j < n) {
                    char d = sql.charAt(j);
                    if (d == '\\' && c != '`' && j + 1 < n) {
                        j += 2;
                        continue;
                    }
                    if (d == c) {
                        // aspas dobradas ('') continuam dentro do texto
                        if (j + 1 < n && sql.charAt(j + 1) == c) {
                            j += 2;
                            continue;
                        }
                        break;
                    }
                    j++;
                }
                int end = Math.min(j + 1, n);
                cur.append(sql, i, end);
                i = end;
            } else if (c == '#' || (c == '-' && i + 1 < n && sql.charAt(i + 1) == '-')) {
                while (i < n && sql.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && i + 1 < n && sql.charAt(i + 1) == '*') {
                int end = sql.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
                cur.append(' ');
            } else if (c == ';') {
                addStatement(out, cur);
                i++;
            } else {
                cur.append(c);
                i++;
            }
        }
        addStatement(out, cur);
        return out;
    }

    private static void addStatement(List<String> out, StringBuilder cur) {
        String s = cur.toString().trim();
        cur.setLength(0);
        if (!s.isEmpty()) {
            out.add(s);
        }
    }

    /** Comandos que devolvem linhas (e não só "linhas afetadas"). */
    public static boolean isQuery(String stmt) {
        int i = 0;
        while (i < stmt.length() && (Character.isWhitespace(stmt.charAt(i)) || stmt.charAt(i) == '(')) {
            i++;
        }
        int j = i;
        while (j < stmt.length() && Character.isLetter(stmt.charAt(j))) {
            j++;
        }
        return QUERY_WORDS.contains(stmt.substring(i, j).toUpperCase(Locale.ROOT));
    }

    /** Script do cliente mariadb: um separador antes de cada comando. */
    public static String mariaDbScript(String sql) {
        return script(sql, "SELECT ROW_COUNT() AS " + AFFECTED + ";\n", "");
    }

    /** Script do sqlite3: modo tabulação, com cabeçalho, parando no primeiro erro. */
    public static String sqliteScript(String sql) {
        return script(sql, "SELECT changes() AS " + AFFECTED + ";\n",
                ".headers on\n.mode tabs\n.nullvalue NULL\n.bail on\n");
    }

    private static String script(String sql, String affectedQuery, String prefix) {
        StringBuilder sb = new StringBuilder(prefix);
        for (String stmt : splitStatements(sql)) {
            sb.append("SELECT '").append(SEP_VALUE).append("' AS ").append(SEP_COLUMN).append(";\n");
            sb.append(stmt).append(";\n");
            if (!isQuery(stmt)) {
                sb.append(affectedQuery);
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ saída

    /** Lê a saída do mariadb ou do sqlite3 e separa um {@link Result} por comando. */
    public static List<Result> parse(String output, boolean mariaDbEscapes) {
        List<Result> results = new ArrayList<>();
        String[] lines = output.replace("\r", "").split("\n", -1);
        int count = lines.length;
        if (count > 0 && lines[count - 1].isEmpty()) {
            count--;
        }
        Result cur = null;
        boolean headerSeen = false;
        for (int i = 0; i < count; i++) {
            String line = lines[i];
            if (line.equals(SEP_COLUMN) && i + 1 < count && lines[i + 1].equals(SEP_VALUE)) {
                finish(cur);
                cur = new Result();
                results.add(cur);
                headerSeen = false;
                i++;
                continue;
            }
            if (isErrorLine(line)) {
                if (cur == null) {
                    cur = new Result();
                    results.add(cur);
                }
                cur.error = line;
                break;
            }
            if (cur == null) {
                continue;
            }
            if (!headerSeen) {
                cur.columns = new ArrayList<>(Arrays.asList(line.split("\t", -1)));
                headerSeen = true;
            } else if (cur.rows.size() >= MAX_ROWS) {
                cur.truncated = true;
            } else {
                String[] parts = line.split("\t", -1);
                List<String> row = new ArrayList<>(parts.length);
                for (String p : parts) {
                    row.add(mariaDbEscapes ? unescape(p) : p);
                }
                cur.rows.add(row);
            }
        }
        finish(cur);
        return results;
    }

    private static boolean isErrorLine(String line) {
        return line.startsWith("ERROR ") || line.startsWith("Parse error")
                || line.startsWith("Runtime error") || line.startsWith("Error:");
    }

    /** Bloco só com a coluna de linhas afetadas vira o número {@code affected}. */
    private static void finish(Result r) {
        if (r == null || r.columns.size() != 1 || !AFFECTED.equals(r.columns.get(0))) {
            return;
        }
        if (!r.rows.isEmpty()) {
            try {
                r.affected = Long.parseLong(r.rows.get(0).get(0).trim());
            } catch (NumberFormatException e) {
                r.affected = 0;
            }
        }
        r.columns = new ArrayList<>();
        r.rows = new ArrayList<>();
    }

    /** Desfaz os escapes do modo batch do MariaDB: \0 \b \n \r \t \\ . */
    public static String unescape(String field) {
        if (field.indexOf('\\') < 0) {
            return field;
        }
        StringBuilder sb = new StringBuilder(field.length());
        for (int i = 0; i < field.length(); i++) {
            char c = field.charAt(i);
            if (c == '\\' && i + 1 < field.length()) {
                char d = field.charAt(i + 1);
                switch (d) {
                    case '0':
                        sb.append('\0');
                        i++;
                        continue;
                    case 'b':
                        sb.append('\b');
                        i++;
                        continue;
                    case 'n':
                        sb.append('\n');
                        i++;
                        continue;
                    case 'r':
                        sb.append('\r');
                        i++;
                        continue;
                    case 't':
                        sb.append('\t');
                        i++;
                        continue;
                    case '\\':
                        sb.append('\\');
                        i++;
                        continue;
                    default:
                        break;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /** Nome de tabela ou coluna entre crases. */
    public static String quoteIdent(String name) {
        return "`" + name.replace("`", "``") + "`";
    }

    // ------------------------------------------------------------ histórico

    /** Junta o histórico num texto só (até 30 consultas). */
    public static String encodeHistory(List<String> history) {
        StringBuilder sb = new StringBuilder();
        int n = Math.min(history.size(), MAX_HISTORY);
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                sb.append(HISTORY_SEP);
            }
            sb.append(history.get(i).replace(HISTORY_SEP, " "));
        }
        return sb.toString();
    }

    public static List<String> decodeHistory(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return out;
        }
        for (String s : text.split(HISTORY_SEP, -1)) {
            if (!s.isEmpty() && out.size() < MAX_HISTORY) {
                out.add(s);
            }
        }
        return out;
    }
}
