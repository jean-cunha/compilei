package com.example.linha.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EditorActivityTest {

    @Test
    public void screenSize_isAtLeast1024x768() {
        // Celular em pé com o console aberto: área larga e baixa.
        assertEquals("1276x768", EditorActivity.screenSize(1080, 650));
        // Área grande: metade dos pixels já basta.
        assertEquals("1280x800", EditorActivity.screenSize(2560, 1600));
    }

    @Test
    public void screenSize_neverPasses2048() {
        String size = EditorActivity.screenSize(1080, 2000);
        assertEquals("1024x1896", size);
        assertEquals("2048x768", EditorActivity.screenSize(4000, 400).replaceAll("x\\d+$", "x768"));
    }

    @Test
    public void navItemDp_fitsInLandscapePhones() {
        assertEquals(76, EditorActivity.navItemDp(1000, 4));
        for (int h : new int[]{320, 360, 411}) {
            int each = EditorActivity.navItemDp(h, 4);
            if (each > 40) {
                assertTrue("altura " + h, 4 * (each + 8) + 12 <= h - 56);
            }
        }
    }

    @Test
    public void isKeyboardVisible_comparesVisibleFrameWithRoot() {
        assertTrue(EditorActivity.isKeyboardVisible(2000, 1100));
        assertFalse(EditorActivity.isKeyboardVisible(2000, 1900));
        assertFalse(EditorActivity.isKeyboardVisible(0, 0));
    }
}
