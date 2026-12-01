package com.example.linha;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SettingsTest {

    @Test
    public void parseMemoryMb_clampsToRange() {
        assertEquals(2048, Settings.parseMemoryMb("99999999999"));
        assertEquals(32, Settings.parseMemoryMb("16"));
        assertEquals(512, Settings.parseMemoryMb("512"));
        assertEquals(512, Settings.parseMemoryMb(" 512 "));
    }

    @Test(expected = NumberFormatException.class)
    public void parseMemoryMb_rejectsText() {
        Settings.parseMemoryMb("abc");
    }

    @Test(expected = NumberFormatException.class)
    public void parseMemoryMb_rejectsEmpty() {
        Settings.parseMemoryMb("");
    }
}
