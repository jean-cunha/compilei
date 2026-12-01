package com.example.linha.vnc;

/**
 * Decide quando a tela virtual escondida deve abrir sozinha: só quando uma
 * janela nova aparece (muita área mudando depois de a tela ficar parada), e
 * nunca por animação. Sem Android.
 */
public class ScreenWatch {

    private static final long NONE = Long.MIN_VALUE;

    private final long quietMs;
    private final float minFraction;
    private final long minGapMs;

    private boolean hidden;
    private long hiddenSince = NONE;
    private long lastRect = NONE;
    private long lastAuto = NONE;
    private boolean unseen;

    public ScreenWatch(long quietMs, float minFraction, long minGapMs) {
        this.quietMs = quietMs;
        this.minFraction = minFraction;
        this.minGapMs = minGapMs;
    }

    public void panelHidden(long now) {
        hidden = true;
        hiddenSince = now;
    }

    public void panelShown(long now) {
        hidden = false;
        unseen = false;
    }

    /** Devolve true se a tela deve abrir sozinha agora. */
    public boolean onRect(int w, int h, int screenW, int screenH, long now) {
        long previous = lastRect;
        lastRect = now;
        if (!hidden) {
            return false;
        }
        unseen = true;
        boolean big = (long) w * h >= minFraction * screenW * screenH;
        boolean wasQuiet = previous == NONE || now - previous >= quietMs;
        boolean hiddenLong = now - hiddenSince > quietMs;
        boolean gapOk = lastAuto == NONE || now - lastAuto > minGapMs;
        if (big && wasQuiet && hiddenLong && gapOk) {
            lastAuto = now;
            return true;
        }
        return false;
    }

    /** Teve mudança na tela enquanto o painel estava escondido. */
    public boolean hasUnseen() {
        return unseen;
    }
}
