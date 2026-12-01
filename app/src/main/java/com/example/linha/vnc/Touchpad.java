package com.example.linha.vnc;

/** Contas do modo touchpad da tela virtual. Sem Android, para dar para testar. */
public final class Touchpad {

    public static final float TAP_MAX_MS = 220, DOUBLE_TAP_GAP_MS = 300, WHEEL_STEP_DP = 36;

    public static final int UNDECIDED = 0, SCROLL = 1, PINCH = 2;

    private static final float PINCH_LN = (float) Math.log(1.15);
    private static final float SCROLL_LN = (float) Math.log(1.08);

    private Touchpad() {
    }

    /** Ganho do cursor: dedo rápido anda mais. Entre 0,8 e 3,0. */
    public static float gain(float speedDpPerMs) {
        return Math.max(0.8f, Math.min(3.0f, 0.8f + 1.4f * speedDpPerMs));
    }

    /** Move o cursor (em pixels da tela do Linux) e o mantém dentro da tela. */
    public static float[] move(float cx, float cy, float dxPx, float dyPx, float gain,
                               float pxPerFbPixel, int fbW, int fbH) {
        float x = cx + dxPx * gain / pxPerFbPixel;
        float y = cy + dyPx * gain / pxPerFbPixel;
        x = Math.max(0, Math.min(fbW - 1, x));
        y = Math.max(0, Math.min(fbH - 1, y));
        return new float[]{x, y};
    }

    /** Toque curto e quase sem andar. */
    public static boolean isTap(long dtMs, float distPx, float slopPx) {
        return dtMs <= TAP_MAX_MS && distPx <= slopPx;
    }

    /** Separa o zoom de pinça da rolagem com dois dedos. */
    public static int classifyTwoFinger(float spanRatio, float focusMovePx, float slopPx) {
        float ln = Math.abs((float) Math.log(spanRatio));
        if (ln > PINCH_LN) {
            return PINCH;
        }
        if (focusMovePx > 2 * slopPx && ln < SCROLL_LN) {
            return SCROLL;
        }
        return UNDECIDED;
    }

    /** Passos inteiros da roda do mouse (com sinal) para o movimento acumulado. */
    public static int wheelSteps(float accumulatedDyPx, float stepPx) {
        return (int) (accumulatedDyPx / stepPx);
    }

    /** Move o deslocamento da imagem se o cursor sair da margem da view. */
    public static float followPan(float pan, float cursorViewPos, float viewSize, float margin) {
        if (cursorViewPos < margin) {
            return pan + (margin - cursorViewPos);
        }
        if (cursorViewPos > viewSize - margin) {
            return pan - (cursorViewPos - (viewSize - margin));
        }
        return pan;
    }
}
