package com.example.linha.ui;

import android.view.View;
import android.widget.ScrollView;

/** Rolagem usada pelas telas com saída de texto. */
public final class Scrolls {

    private Scrolls() {
    }

    /**
     * Rola até o fim sem mexer no foco.
     *
     * <p>Não use {@code fullScroll(View.FOCUS_DOWN)}: ele passa o foco para o
     * último filho focável (o texto selecionável da saída) e o campo de
     * digitação perde o foco, então o que se digita depois não vai a lugar
     * nenhum.</p>
     */
    public static void scrollToBottom(ScrollView scroll) {
        // O post roda depois do layout do texto novo, quando a altura já é a final.
        scroll.post(() -> {
            if (scroll.getChildCount() == 0) {
                return;
            }
            View child = scroll.getChildAt(0);
            int bottom = child.getBottom() + scroll.getPaddingBottom() - scroll.getHeight();
            scroll.scrollTo(0, Math.max(0, bottom));
        });
    }
}
