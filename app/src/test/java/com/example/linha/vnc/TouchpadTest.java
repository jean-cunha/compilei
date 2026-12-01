package com.example.linha.vnc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TouchpadTest {

    @Test
    public void gainIsClamped() {
        assertEquals(0.8f, Touchpad.gain(0), 0.0001f);
        assertEquals(3.0f, Touchpad.gain(10), 0.0001f);
        assertEquals(1.5f, Touchpad.gain(0.5f), 0.0001f);
    }

    @Test
    public void moveStaysInsideScreen() {
        float[] p = Touchpad.move(10, 10, -500, -500, 1, 1, 800, 600);
        assertEquals(0, p[0], 0);
        assertEquals(0, p[1], 0);
        p = Touchpad.move(790, 590, 500, 500, 1, 1, 800, 600);
        assertEquals(799, p[0], 0);
        assertEquals(599, p[1], 0);
        p = Touchpad.move(100, 100, 20, 10, 2, 2, 800, 600);
        assertEquals(120, p[0], 0.001f);
        assertEquals(110, p[1], 0.001f);
    }

    @Test
    public void tap() {
        assertTrue(Touchpad.isTap(100, 3, 8));
        assertFalse(Touchpad.isTap(300, 3, 8));
        assertFalse(Touchpad.isTap(100, 20, 8));
    }

    @Test
    public void twoFingerClassification() {
        assertEquals(Touchpad.PINCH, Touchpad.classifyTwoFinger(1.3f, 0, 10));
        assertEquals(Touchpad.PINCH, Touchpad.classifyTwoFinger(0.7f, 0, 10));
        assertEquals(Touchpad.SCROLL, Touchpad.classifyTwoFinger(1.0f, 100, 10));
        assertEquals(Touchpad.UNDECIDED, Touchpad.classifyTwoFinger(1.05f, 0, 10));
    }

    @Test
    public void wheelSteps() {
        assertEquals(-2, Touchpad.wheelSteps(-80, 36));
        assertEquals(0, Touchpad.wheelSteps(20, 36));
        assertEquals(1, Touchpad.wheelSteps(40, 36));
    }

    @Test
    public void followPanKeepsCursorVisible() {
        assertEquals(5f, Touchpad.followPan(5, 300, 1000, 150), 0);
        assertEquals(55f, Touchpad.followPan(5, 100, 1000, 150), 0.001f);
        assertEquals(-45f, Touchpad.followPan(5, 900, 1000, 150), 0.001f);
    }
}
