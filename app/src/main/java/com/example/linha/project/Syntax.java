package com.example.linha.project;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Destaque de sintaxe simples (palavras-chave, comentários, textos e números)
 * para as linguagens que não são Java. Não depende do Android.
 *
 * <p>O Java usa o analisador completo do editor; aqui basta uma varredura
 * única do texto, sem gramática.</p>
 */
public final class Syntax {

    public static final int KEYWORD = 1;
    public static final int COMMENT = 2;
    public static final int LITERAL = 3;
    /** Atributo de HTML ou propriedade de CSS. */
    public static final int ATTRIBUTE = 4;

    private static final int MODE_GENERIC = 0;
    private static final int MODE_HTML = 1;
    private static final int MODE_CSS = 2;

    /** Recebe cada pedaço colorido. Nunca passa de uma linha. */
    public interface Sink {
        void token(int line, int startColumn, int endColumn, int kind);
    }

    private static final String PYTHON_WORDS = "False None True and as assert async await break class "
            + "continue def del elif else except finally for from global if import in is lambda "
            + "nonlocal not or pass raise return try while with yield match case";
    private static final String C_WORDS = "auto break case char const continue default do double else "
            + "enum extern float for goto if inline int long register restrict return short signed "
            + "sizeof static struct switch typedef union unsigned void volatile while bool true false NULL";
    private static final String CPP_WORDS = C_WORDS + " class namespace template typename public "
            + "private protected virtual override new delete this using try catch throw nullptr "
            + "operator friend explicit constexpr noexcept static_cast const_cast dynamic_cast "
            + "reinterpret_cast";
    private static final String JS_WORDS = "break case catch class const continue debugger default "
            + "delete do else export extends finally for function if import in instanceof let new "
            + "return super switch this throw try typeof var void while with yield async await of "
            + "true false null undefined";
    private static final String GO_WORDS = "break case chan const continue default defer else "
            + "fallthrough for func go goto if import interface map package range return select "
            + "struct switch type var true false nil iota int string bool float64 byte rune error";
    private static final String LUA_WORDS = "and break do else elseif end false for function goto if "
            + "in local nil not or repeat return then true until while";
    private static final String SH_WORDS = "if then else elif fi case esac for while until do done in "
            + "function return exit echo read local export";

    private static final String SQL_WORDS = "SELECT FROM WHERE INSERT INTO VALUES UPDATE SET DELETE "
            + "CREATE TABLE DATABASE SCHEMA DROP ALTER ADD COLUMN PRIMARY KEY FOREIGN REFERENCES NOT "
            + "NULL DEFAULT AUTO_INCREMENT AUTOINCREMENT UNIQUE INDEX JOIN LEFT RIGHT INNER OUTER "
            + "CROSS ON AS AND OR IN IS LIKE BETWEEN ORDER BY GROUP HAVING LIMIT OFFSET DISTINCT "
            + "COUNT SUM AVG MIN MAX INT INTEGER BIGINT VARCHAR TEXT CHAR DATE DATETIME TIMESTAMP "
            + "BOOLEAN DECIMAL FLOAT DOUBLE REAL BLOB IF EXISTS SHOW TABLES DATABASES USE DESCRIBE "
            + "EXPLAIN UNION ALL CASE WHEN THEN ELSE END TRUE FALSE GRANT REVOKE TO IDENTIFIED USER "
            + "BEGIN COMMIT ROLLBACK TRANSACTION VIEW TRIGGER PRAGMA WITH ASC DESC";

    private static final Syntax PYTHON = new Syntax(PYTHON_WORDS, null, null, "#", false, true, false);
    private static final Syntax C = new Syntax(C_WORDS, "/*", "*/", "//", true, false, false);
    private static final Syntax CPP = new Syntax(CPP_WORDS, "/*", "*/", "//", true, false, false);
    private static final Syntax JS = new Syntax(JS_WORDS, "/*", "*/", "//", false, false, true);
    private static final Syntax GO = new Syntax(GO_WORDS, "/*", "*/", "//", false, false, true);
    private static final Syntax LUA = new Syntax(LUA_WORDS, "--[[", "]]", "--", false, false, false);
    private static final Syntax SH = new Syntax(SH_WORDS, null, null, "#", false, false, false);
    private static final Syntax HTML = new Syntax("", null, null, null, false, false, false,
            MODE_HTML, false);
    private static final Syntax CSS = new Syntax("", null, null, null, false, false, false,
            MODE_CSS, false);
    private static final Syntax SQL = new Syntax(SQL_WORDS, "/*", "*/", "--", false, false, true,
            MODE_GENERIC, true);

    private final Set<String> keywords;
    private final String blockOpen;
    private final String blockClose;
    private final String lineComment;
    /** C e C++: "#include" e parecidos. */
    private final boolean directives;
    /** Python: textos com três aspas. */
    private final boolean tripleQuotes;
    /** JS e Go: textos entre crases. */
    private final boolean backticks;
    /** HTML, CSS ou varredura geral. */
    private final int mode;
    /** SQL: palavras sem diferenciar maiúsculas. */
    private final boolean ignoreCase;

    private Syntax(String words, String blockOpen, String blockClose, String lineComment,
                   boolean directives, boolean tripleQuotes, boolean backticks) {
        this(words, blockOpen, blockClose, lineComment, directives, tripleQuotes, backticks,
                MODE_GENERIC, false);
    }

    private Syntax(String words, String blockOpen, String blockClose, String lineComment,
                   boolean directives, boolean tripleQuotes, boolean backticks, int mode,
                   boolean ignoreCase) {
        this.mode = mode;
        this.ignoreCase = ignoreCase;
        this.keywords = new HashSet<>(Arrays.asList(words.split(" ")));
        this.blockOpen = blockOpen;
        this.blockClose = blockClose;
        this.lineComment = lineComment;
        this.directives = directives;
        this.tripleQuotes = tripleQuotes;
        this.backticks = backticks;
    }

    /** Sintaxe do arquivo, ou {@code null} para Java e extensões desconhecidas. */
    public static Syntax forFileName(String fileName) {
        if (fileName == null) {
            return null;
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0) {
            return null;
        }
        switch (fileName.substring(dot + 1).toLowerCase(Locale.ROOT)) {
            case "py":
            case "pyw":
                return PYTHON;
            case "c":
            case "h":
                return C;
            case "cpp":
            case "cc":
            case "cxx":
            case "hpp":
            case "hh":
                return CPP;
            case "js":
            case "mjs":
            case "cjs":
                return JS;
            case "go":
                return GO;
            case "lua":
                return LUA;
            case "sh":
                return SH;
            case "html":
            case "htm":
                return HTML;
            case "css":
                return CSS;
            case "sql":
                return SQL;
            default:
                return null;
        }
    }

    /** Varre o texto e avisa cada pedaço colorido, em ordem. */
    public void scan(CharSequence text, Sink sink) {
        Scan s = new Scan(text, sink);
        int n = text.length();
        if (mode == MODE_HTML) {
            scanHtml(s);
            return;
        }
        if (mode == MODE_CSS) {
            scanCss(s);
            return;
        }
        while (s.pos < n) {
            char c = text.charAt(s.pos);
            if (c == '\n') {
                s.newline();
            } else if (blockOpen != null && s.startsWith(blockOpen)) {
                int end = s.indexOf(blockClose, s.pos + blockOpen.length());
                s.emit(s.pos, end < 0 ? n : end + blockClose.length(), COMMENT);
            } else if (s.startsWith(lineComment) && (!lineComment.equals("#") || s.afterSpace())) {
                int end = s.endOfLine(s.pos);
                s.emit(s.pos, end, COMMENT);
            } else if (directives && c == '#' && s.onlySpaceBefore()) {
                int end = s.pos + 1;
                while (end < n && Character.isLetter(text.charAt(end))) {
                    end++;
                }
                if (end > s.pos + 1) {
                    s.emit(s.pos, end, KEYWORD);
                } else {
                    s.pos++;
                }
            } else if (tripleQuotes && (s.startsWith("\"\"\"") || s.startsWith("'''"))) {
                String q = text.subSequence(s.pos, s.pos + 3).toString();
                s.emit(s.pos, s.endOfQuote(s.pos + 3, q, true), LITERAL);
            } else if (backticks && c == '`') {
                s.emit(s.pos, s.endOfQuote(s.pos + 1, "`", true), LITERAL);
            } else if (c == '"' || c == '\'') {
                s.emit(s.pos, s.endOfQuote(s.pos + 1, String.valueOf(c), false), LITERAL);
            } else if (c >= '0' && c <= '9') {
                int end = s.pos + 1;
                while (end < n && isNumberPart(text.charAt(end))) {
                    end++;
                }
                s.emit(s.pos, end, LITERAL);
            } else if (isIdentStart(c)) {
                int end = s.pos + 1;
                while (end < n && isIdentPart(text.charAt(end))) {
                    end++;
                }
                String word = text.subSequence(s.pos, end).toString();
                if (keywords.contains(ignoreCase ? word.toUpperCase(Locale.ROOT) : word)) {
                    s.emit(s.pos, end, KEYWORD);
                } else {
                    s.pos = end;
                }
            } else {
                s.pos++;
            }
        }
    }


    // ---------------------------------------------------------------- HTML

    private static void scanHtml(Scan s) {
        CharSequence text = s.text;
        int n = text.length();
        while (s.pos < n) {
            char c = text.charAt(s.pos);
            if (c == '\n') {
                s.newline();
            } else if (s.startsWith("<!--")) {
                int end = s.indexOf("-->", s.pos + 4);
                s.emit(s.pos, end < 0 ? n : end + 3, COMMENT);
            } else if (c == '<' && s.pos + 1 < n && text.charAt(s.pos + 1) == '!') {
                int end = s.pos + 2;
                while (end < n && Character.isLetter(text.charAt(end))) {
                    end++;
                }
                s.emit(s.pos, end, KEYWORD);
                scanTag(s, null);
            } else if (c == '<' && s.pos + 1 < n && (isLetter(text.charAt(s.pos + 1))
                    || (text.charAt(s.pos + 1) == '/' && s.pos + 2 < n
                    && isLetter(text.charAt(s.pos + 2))))) {
                boolean closing = text.charAt(s.pos + 1) == '/';
                int start = s.pos + (closing ? 2 : 1);
                int end = start;
                while (end < n && isHtmlNamePart(text.charAt(end))) {
                    end++;
                }
                String name = text.subSequence(start, end).toString().toLowerCase(Locale.ROOT);
                s.pos = start;
                s.emit(start, end, KEYWORD);
                scanTag(s, closing ? null : name);
            } else {
                s.pos++;
            }
        }
    }

    /** Dentro da tag, até o {@code >}: atributos e valores entre aspas. */
    private static void scanTag(Scan s, String tagName) {
        CharSequence text = s.text;
        int n = text.length();
        while (s.pos < n) {
            char c = text.charAt(s.pos);
            if (c == '>') {
                s.pos++;
                break;
            } else if (c == '\n') {
                s.newline();
            } else if (c == '"' || c == '\'') {
                s.emit(s.pos, s.endOfQuote(s.pos + 1, String.valueOf(c), true), LITERAL);
            } else if (isLetter(c) || c == '_' || c == ':' || c == '@') {
                int end = s.pos + 1;
                while (end < n && isHtmlNamePart(text.charAt(end))) {
                    end++;
                }
                s.emit(s.pos, end, ATTRIBUTE);
            } else {
                s.pos++;
            }
        }
        // O conteúdo de script e style fica sem cor, de propósito.
        if (("script".equals(tagName) || "style".equals(tagName)) && s.pos < n) {
            int end = s.indexOfIgnoreCase("</" + tagName, s.pos);
            s.skipTo(end < 0 ? n : end);
        }
    }

    private static boolean isLetter(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
    }

    private static boolean isHtmlNamePart(char c) {
        return isLetter(c) || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == ':'
                || c == '.' || c == '@';
    }

    // ----------------------------------------------------------------- CSS

    private static void scanCss(Scan s) {
        CharSequence text = s.text;
        int n = text.length();
        // true = bloco de declarações; false = bloco de regras (@media)
        java.util.ArrayList<Boolean> stack = new java.util.ArrayList<>();
        boolean atRule = false;
        boolean freshStatement = true;
        boolean inValue = false;
        while (s.pos < n) {
            char c = text.charAt(s.pos);
            boolean decl = !stack.isEmpty() && stack.get(stack.size() - 1);
            if (c == '\n') {
                s.newline();
            } else if (s.startsWith("/*")) {
                int end = s.indexOf("*/", s.pos + 2);
                s.emit(s.pos, end < 0 ? n : end + 2, COMMENT);
            } else if (c == '"' || c == '\'') {
                s.emit(s.pos, s.endOfQuote(s.pos + 1, String.valueOf(c), false), LITERAL);
                freshStatement = false;
            } else if (c == '{') {
                stack.add(!atRule);
                atRule = false;
                freshStatement = true;
                inValue = false;
                s.pos++;
            } else if (c == '}') {
                if (!stack.isEmpty()) {
                    stack.remove(stack.size() - 1);
                }
                atRule = false;
                freshStatement = true;
                inValue = false;
                s.pos++;
            } else if (c == ';') {
                atRule = false;
                freshStatement = true;
                inValue = false;
                s.pos++;
            } else if (c == ' ' || c == '\t' || c == '\r') {
                s.pos++;
            } else {
                if (freshStatement && c == '@') {
                    atRule = true;
                }
                freshStatement = false;
                cssToken(s, decl, inValue);
                if (decl && s.pos > 0 && text.charAt(s.pos - 1) == ':' && !inValue) {
                    inValue = true;
                }
            }
        }
    }

    /** Um item de CSS: número, cor, nome de propriedade ou seletor. */
    private static void cssToken(Scan s, boolean decl, boolean inValue) {
        CharSequence text = s.text;
        int n = text.length();
        char c = text.charAt(s.pos);
        char next = s.pos + 1 < n ? text.charAt(s.pos + 1) : ' ';
        boolean digit = c >= '0' && c <= '9';
        if (digit || ((c == '.' || c == '-') && next >= '0' && next <= '9')) {
            int end = s.pos + 1;
            while (end < n && (isIdentPart(text.charAt(end)) || text.charAt(end) == '.'
                    || text.charAt(end) == '%')) {
                end++;
            }
            s.emit(s.pos, end, LITERAL);
        } else if (c == '#' && decl) {
            int end = s.pos + 1;
            while (end < n && isIdentPart(text.charAt(end))) {
                end++;
            }
            s.emit(s.pos, end, end > s.pos + 1 ? LITERAL : KEYWORD);
        } else if (c == '.' || c == '#' || c == '@' || isIdentStart(c) || c == '-') {
            int end = s.pos + 1;
            while (end < n && (isIdentPart(text.charAt(end)) || text.charAt(end) == '-')) {
                end++;
            }
            if (end == s.pos + 1 && (c == '.' || c == '#' || c == '-')) {
                s.pos++;
            } else if (decl) {
                int k = end;
                while (k < n && (text.charAt(k) == ' ' || text.charAt(k) == '\t')) {
                    k++;
                }
                if (!inValue && k < n && text.charAt(k) == ':' && isIdentStart(c == '-' ? '_' : c)) {
                    s.emit(s.pos, end, ATTRIBUTE);
                } else {
                    s.pos = end;
                }
            } else {
                s.emit(s.pos, end, KEYWORD);
            }
        } else {
            s.pos++;
        }
    }

    private static boolean isIdentStart(char c) {
        return c == '_' || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
    }

    private static boolean isIdentPart(char c) {
        return isIdentStart(c) || (c >= '0' && c <= '9');
    }

    private static boolean isNumberPart(char c) {
        return isIdentPart(c) || c == '.';
    }

    /** Estado da varredura: posição, linha atual e onde ela começa. */
    private static final class Scan {
        final CharSequence text;
        final Sink sink;
        int pos;
        int line;
        int lineStart;

        Scan(CharSequence text, Sink sink) {
            this.text = text;
            this.sink = sink;
        }

        void newline() {
            pos++;
            line++;
            lineStart = pos;
        }

        /** Anda até {@code end} sem pintar, contando as linhas. */
        void skipTo(int end) {
            while (pos < end && pos < text.length()) {
                if (text.charAt(pos) == '\n') {
                    newline();
                } else {
                    pos++;
                }
            }
        }

        int indexOfIgnoreCase(String s, int from) {
            int n = s.length();
            for (int i = from; i + n <= text.length(); i++) {
                int k = 0;
                while (k < n && Character.toLowerCase(text.charAt(i + k)) == s.charAt(k)) {
                    k++;
                }
                if (k == n) {
                    return i;
                }
            }
            return -1;
        }

        boolean startsWith(String s) {
            int n = s.length();
            if (pos + n > text.length()) {
                return false;
            }
            for (int i = 0; i < n; i++) {
                if (text.charAt(pos + i) != s.charAt(i)) {
                    return false;
                }
            }
            return true;
        }

        int indexOf(String s, int from) {
            int n = s.length();
            for (int i = from; i + n <= text.length(); i++) {
                int k = 0;
                while (k < n && text.charAt(i + k) == s.charAt(k)) {
                    k++;
                }
                if (k == n) {
                    return i;
                }
            }
            return -1;
        }

        int endOfLine(int from) {
            int i = from;
            while (i < text.length() && text.charAt(i) != '\n') {
                i++;
            }
            return i;
        }

        /** Começo da linha ou depois de espaço (para o "#" de comentário). */
        boolean afterSpace() {
            return pos == lineStart || Character.isWhitespace(text.charAt(pos - 1));
        }

        boolean onlySpaceBefore() {
            for (int i = lineStart; i < pos; i++) {
                char c = text.charAt(i);
                if (c != ' ' && c != '\t') {
                    return false;
                }
            }
            return true;
        }

        /**
         * Fim do texto entre aspas que começou antes de {@code from}. Aspas
         * simples e duplas acabam no fim da linha; crase e três aspas não.
         */
        int endOfQuote(int from, String quote, boolean multiline) {
            int n = text.length();
            int i = from;
            while (i < n) {
                char c = text.charAt(i);
                if (c == '\\') {
                    i += (i + 1 < n && text.charAt(i + 1) == '\n' && !multiline) ? 1 : 2;
                    continue;
                }
                if (c == '\n' && !multiline) {
                    return i;
                }
                int k = 0;
                while (k < quote.length() && i + k < n && text.charAt(i + k) == quote.charAt(k)) {
                    k++;
                }
                if (k == quote.length()) {
                    return i + k;
                }
                i++;
            }
            return n;
        }

        /** Avisa o trecho [start, end), partido por linha, e anda até o fim. */
        void emit(int start, int end, int kind) {
            int e = Math.min(end, text.length());
            int segStart = start;
            for (int i = start; i < e; i++) {
                if (text.charAt(i) == '\n') {
                    report(segStart, i, kind);
                    line++;
                    lineStart = i + 1;
                    segStart = i + 1;
                }
            }
            report(segStart, e, kind);
            pos = e;
        }

        private void report(int from, int to, int kind) {
            if (to > from) {
                sink.token(line, from - lineStart, to - lineStart, kind);
            }
        }
    }
}
