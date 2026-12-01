package com.example.linha.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class SyntaxTest {

    private static List<String> scan(String file, String code) {
        Syntax syntax = Syntax.forFileName(file);
        assertNotNull(syntax);
        List<String> out = new ArrayList<>();
        syntax.scan(code, (line, start, end, kind) -> out.add(line + ":" + start + "-" + end + ":" + kind));
        return out;
    }

    @Test
    public void python_keywordAndComment() {
        List<String> t = scan("a.py", "def f(): # c");
        assertEquals("0:0-3:" + Syntax.KEYWORD, t.get(0));
        assertEquals("0:9-12:" + Syntax.COMMENT, t.get(1));
        assertEquals(2, t.size());
    }

    @Test
    public void python_hashInsideStringIsNotComment() {
        List<String> t = scan("a.py", "\"a#b\"");
        assertEquals(1, t.size());
        assertEquals("0:0-5:" + Syntax.LITERAL, t.get(0));
    }

    @Test
    public void c_directiveIsKeyword() {
        List<String> t = scan("a.c", "#include <stdio.h>\nint x = 10;");
        assertEquals("0:0-8:" + Syntax.KEYWORD, t.get(0));
        assertEquals("1:0-3:" + Syntax.KEYWORD, t.get(1));
        assertEquals("1:8-10:" + Syntax.LITERAL, t.get(2));
    }

    @Test
    public void javascript_templateStringSpansTwoLines() {
        List<String> t = scan("a.js", "x = `ab\ncd`;");
        assertEquals("0:4-7:" + Syntax.LITERAL, t.get(0));
        assertEquals("1:0-3:" + Syntax.LITERAL, t.get(1));
        assertEquals(2, t.size());
    }

    @Test
    public void lua_blockComment() {
        List<String> t = scan("a.lua", "--[[ x ]] end");
        assertEquals("0:0-9:" + Syntax.COMMENT, t.get(0));
        assertEquals("0:10-13:" + Syntax.KEYWORD, t.get(1));
    }

    @Test
    public void shell_hashAfterDollarIsNotComment() {
        List<String> t = scan("a.sh", "echo $#");
        assertEquals(1, t.size());
        assertEquals("0:0-4:" + Syntax.KEYWORD, t.get(0));
    }

    @Test
    public void javaAndUnknownHaveNoSyntax() {
        assertNull(Syntax.forFileName("Main.java"));
        assertNull(Syntax.forFileName("a.txt"));
        assertNull(Syntax.forFileName("semponto"));
    }

    @Test
    public void html_tagAttributeAndValue() {
        List<String> t = scan("a.html", "<a href=\"x\">");
        assertEquals("0:1-2:" + Syntax.KEYWORD, t.get(0));
        assertEquals("0:3-7:" + Syntax.ATTRIBUTE, t.get(1));
        assertEquals("0:8-11:" + Syntax.LITERAL, t.get(2));
        assertEquals(3, t.size());
    }

    @Test
    public void html_commentDoctypeAndScriptContent() {
        List<String> t = scan("a.html", "<!-- c -->");
        assertEquals("0:0-10:" + Syntax.COMMENT, t.get(0));
        List<String> d = scan("a.htm", "<!DOCTYPE html>");
        assertEquals("0:0-9:" + Syntax.KEYWORD, d.get(0));
        // O conteúdo de script não ganha cor; a tag de fechamento volta a ter.
        List<String> s = scan("a.html", "<script>var if = \"a\";</script>");
        assertEquals("0:1-7:" + Syntax.KEYWORD, s.get(0));
        assertEquals("0:23-29:" + Syntax.KEYWORD, s.get(1));
        assertEquals(2, s.size());
    }

    @Test
    public void css_propertyAndSelector() {
        List<String> t = scan("a.css", ".btn { color: red; }");
        assertEquals("0:0-4:" + Syntax.KEYWORD, t.get(0));
        assertEquals("0:7-12:" + Syntax.ATTRIBUTE, t.get(1));
        assertEquals(2, t.size());
    }

    @Test
    public void css_numbersColorsAndComments() {
        List<String> t = scan("a.css", "p { margin: 10px; color: #abc123; } /* x */");
        assertEquals("0:0-1:" + Syntax.KEYWORD, t.get(0));
        assertEquals("0:4-10:" + Syntax.ATTRIBUTE, t.get(1));
        assertEquals("0:12-16:" + Syntax.LITERAL, t.get(2));
        assertEquals("0:18-23:" + Syntax.ATTRIBUTE, t.get(3));
        assertEquals("0:25-32:" + Syntax.LITERAL, t.get(4));
        assertEquals("0:36-43:" + Syntax.COMMENT, t.get(5));
    }

    @Test
    public void sql_keywordsIgnoreCaseCommentsAndStrings() {
        List<String> k = scan("a.sql", "select");
        assertEquals("0:0-6:" + Syntax.KEYWORD, k.get(0));
        List<String> c = scan("a.sql", "-- c");
        assertEquals("0:0-4:" + Syntax.COMMENT, c.get(0));
        List<String> q = scan("a.sql", "'a;b'");
        assertEquals(1, q.size());
        assertEquals("0:0-5:" + Syntax.LITERAL, q.get(0));
        List<String> n = scan("a.sql", "nome_coluna");
        assertEquals(0, n.size());
    }
}
