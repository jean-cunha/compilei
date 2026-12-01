package com.example.linha.vnc;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ScreenWatchTest {

    private static ScreenWatch watch() {
        return new ScreenWatch(1500, 0.2f, 10000);
    }

    @Test
    public void bigRectAfterQuietAndHiddenOpens() {
        ScreenWatch w = watch();
        w.panelHidden(0);
        assertTrue(w.onRect(800, 600, 1000, 800, 2000));
    }

    @Test
    public void constantAnimationNeverOpens() {
        ScreenWatch w = watch();
        w.panelHidden(0);
        for (long t = 100; t <= 6000; t += 100) {
            assertFalse(w.onRect(1000, 800, 1000, 800, t));
        }
        assertTrue(w.hasUnseen());
    }

    @Test
    public void smallRectDoesNotOpenButMarksUnseen() {
        ScreenWatch w = watch();
        w.panelHidden(0);
        assertFalse(w.hasUnseen());
        assertFalse(w.onRect(10, 10, 1000, 800, 3000));
        assertTrue(w.hasUnseen());
        w.panelShown(4000);
        assertFalse(w.hasUnseen());
    }

    @Test
    public void doesNotOpenAgainBeforeMinGap() {
        ScreenWatch w = watch();
        w.panelHidden(0);
        assertTrue(w.onRect(800, 600, 1000, 800, 2000));
        w.panelShown(2100);
        w.panelHidden(3000);
        assertFalse(w.onRect(800, 600, 1000, 800, 6000));
        w.panelShown(6100);
        w.panelHidden(7000);
        assertTrue(w.onRect(800, 600, 1000, 800, 13000));
    }

    @Test
    public void notHiddenLongEnoughDoesNotOpen() {
        ScreenWatch w = watch();
        w.panelHidden(5000);
        assertFalse(w.onRect(800, 600, 1000, 800, 5500));
    }
}
