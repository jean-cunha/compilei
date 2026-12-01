package com.example.linha.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ThemesTest {

    @Test
    public void normalize_unknownFallsBackToPurple() {
        assertEquals("roxo", Themes.normalize(null));
        assertEquals("roxo", Themes.normalize("xyz"));
    }

    @Test
    public void normalize_keepsKnownThemes() {
        assertEquals("claro", Themes.normalize("claro"));
        assertEquals("verde", Themes.normalize("verde"));
        assertEquals("roxo", Themes.normalize("roxo"));
    }
}
