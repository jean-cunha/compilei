package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class DatabaseTest {

    @Test
    public void splitStatements_respectsQuotesAndComments() {
        List<String> parts = Database.splitStatements(
                "select 1; insert into t values ('a;b'); -- x;\n/* ; */ select 2");
        assertEquals(3, parts.size());
        assertEquals("select 1", parts.get(0));
        assertEquals("insert into t values ('a;b')", parts.get(1));
        assertEquals("select 2", parts.get(2));
    }

    @Test
    public void mariaDbScript_separatorsAndRowCount() {
        String script = Database.mariaDbScript("select 1; insert into t values (1)");
        assertEquals(2, count(script, "SELECT '--compilei--' AS compilei_sep;"));
        assertEquals(1, count(script, "ROW_COUNT()"));
        assertTrue(script.indexOf("ROW_COUNT()") > script.indexOf("insert into t"));
    }

    @Test
    public void sqliteScript_hasHeadersAndChanges() {
        String script = Database.sqliteScript("delete from t");
        assertTrue(script.startsWith(".headers on\n.mode tabs"));
        assertTrue(script.contains("changes()"));
    }

    @Test
    public void parse_rowsWithEscapesAndNull() {
        String out = "compilei_sep\n--compilei--\nid\tnome\n1\tAna\\nSilva\n2\tNULL\n";
        List<Database.Result> r = Database.parse(out, true);
        assertEquals(1, r.size());
        assertEquals(2, r.get(0).columns.size());
        assertEquals("Ana\nSilva", r.get(0).rows.get(0).get(1));
        assertEquals("NULL", r.get(0).rows.get(1).get(1));
        assertNull(r.get(0).error);
    }

    @Test
    public void parse_affectedBlock() {
        String out = "compilei_sep\n--compilei--\ncompilei_afetadas\n1\n";
        List<Database.Result> r = Database.parse(out, true);
        assertEquals(1, r.get(0).affected);
        assertTrue(r.get(0).columns.isEmpty());
    }

    @Test
    public void parse_mariaDbError() {
        String out = "compilei_sep\n--compilei--\nERROR 1064 (42000) at line 3: erro de sintaxe\n";
        List<Database.Result> r = Database.parse(out, true);
        assertEquals(1, r.size());
        assertNotNull(r.get(0).error);
        assertTrue(r.get(0).error.startsWith("ERROR 1064"));
    }

    @Test
    public void parse_emptyBlock() {
        String out = "compilei_sep\n--compilei--\n";
        List<Database.Result> r = Database.parse(out, true);
        assertEquals(1, r.size());
        assertTrue(r.get(0).columns.isEmpty());
        assertTrue(r.get(0).rows.isEmpty());
        assertEquals(-1, r.get(0).affected);
    }

    @Test
    public void parse_sqliteParseError() {
        String out = "compilei_sep\n--compilei--\nParse error near line 2: near \"xx\": syntax error\n";
        List<Database.Result> r = Database.parse(out, false);
        assertEquals(1, r.size());
        assertTrue(r.get(0).error.startsWith("Parse error"));
    }

    @Test
    public void parse_twoBlocks_andTruncation() {
        StringBuilder sb = new StringBuilder("compilei_sep\n--compilei--\nn\n");
        for (int i = 0; i < 600; i++) {
            sb.append(i).append('\n');
        }
        sb.append("compilei_sep\n--compilei--\nx\n7\n");
        List<Database.Result> r = Database.parse(sb.toString(), false);
        assertEquals(2, r.size());
        assertEquals(500, r.get(0).rows.size());
        assertTrue(r.get(0).truncated);
        assertFalse(r.get(1).truncated);
    }

    @Test
    public void quoteIdent_doublesBackticks() {
        assertEquals("`a``b`", Database.quoteIdent("a`b"));
    }

    @Test
    public void isQuery_detectsReadingCommands() {
        assertTrue(Database.isQuery("  with x as (select 1) select * from x"));
        assertTrue(Database.isQuery("show tables"));
        assertTrue(Database.isQuery("(select 1)"));
        assertFalse(Database.isQuery("insert into t values (1)"));
    }

    @Test
    public void history_roundTripAndCut() {
        List<String> list = new ArrayList<>();
        for (int i = 0; i < 35; i++) {
            list.add("select " + i);
        }
        List<String> back = Database.decodeHistory(Database.encodeHistory(list));
        assertEquals(30, back.size());
        assertEquals("select 0", back.get(0));
        assertTrue(Database.decodeHistory("").isEmpty());
    }

    @Test
    public void commands_haveExpectedPieces() {
        String start = Database.startServerCommand();
        assertTrue(start.contains("--bind-address=127.0.0.1"));
        assertTrue(start.contains("mariadb-install-db"));
        assertTrue(Database.setupUsersSql().contains("'app'@'127.0.0.1'"));
        assertTrue(Database.mariaDbCommand("teste").contains("--database='teste'"));
        assertTrue(Database.sqliteCommand("/root/projetos/P/a.db").contains("sqlite3 -batch '/root/projetos/P/a.db'"));
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + 1)) {
            n++;
        }
        return n;
    }
}
