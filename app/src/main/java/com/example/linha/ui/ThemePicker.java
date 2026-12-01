package com.example.linha.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.core.content.res.ResourcesCompat;

import com.example.linha.R;

/**
 * Três cartões lado a lado, cada um com a miniatura do editor num tema. Tocar
 * grava o tema ({@link Themes#set}) e avisa o {@link Listener}, que costuma
 * chamar {@code recreate()}. Usado na primeira abertura e nas Configurações.
 */
public class ThemePicker extends LinearLayout {

    /** Chamado depois de o novo tema ser gravado. */
    public interface Listener {
        void onThemeChosen(String id);
    }

    private final String[] ids = Themes.all();
    private final LinearLayout[] cards = new LinearLayout[ids.length];
    private Listener listener;
    private boolean locked;

    public ThemePicker(@NonNull Context context) {
        this(context, null);
    }

    public ThemePicker(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        String current = Themes.current(context);
        for (int i = 0; i < ids.length; i++) {
            String id = ids[i];
            LinearLayout card = buildCard(id);
            LayoutParams lp = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.setMarginStart(dp(10));
            }
            addView(card, lp);
            cards[i] = card;
            card.setOnClickListener(v -> choose(id));
        }
        markSelected(current);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Com a instalação rodando a troca fica desligada. */
    public void setLocked(boolean locked) {
        this.locked = locked;
        setAlpha(locked ? 0.5f : 1f);
    }

    private void choose(String id) {
        if (locked || id.equals(Themes.current(getContext()))) {
            return;
        }
        Themes.set(getContext(), id);
        markSelected(id);
        if (listener != null) {
            listener.onThemeChosen(id);
        }
    }

    private LinearLayout buildCard(String id) {
        Context context = getContext();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(8), dp(8), dp(8), dp(10));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(Themes.label(context, id));

        SwatchView swatch = new SwatchView(context, id);
        card.addView(swatch, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(84)));

        TextView name = new TextView(context);
        name.setText(shortName(id));
        name.setTextSize(13);
        name.setGravity(Gravity.CENTER);
        name.setTypeface(ResourcesCompat.getFont(context, R.font.space_grotesk));
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        card.addView(name, lp);
        return card;
    }

    private String shortName(String id) {
        String full = Themes.label(getContext(), id);
        int paren = full.indexOf(" (");
        return paren > 0 ? full.substring(0, paren) : full;
    }

    private void markSelected(String current) {
        Context context = getContext();
        for (int i = 0; i < ids.length; i++) {
            boolean on = ids[i].equals(current);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            bg.setColor(Themes.color(context, R.attr.pdSurface));
            bg.setStroke(on ? dp(2) : dp(1),
                    Themes.color(context, on ? R.attr.pdAccent : R.attr.pdBorder));
            cards[i].setBackground(bg);
            TextView name = (TextView) cards[i].getChildAt(1);
            name.setTextColor(Themes.color(context, on ? R.attr.pdAccentLight : R.attr.pdMuted));
            name.setTypeface(name.getTypeface(), on ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** Miniatura do editor, pintada com as cores do tema {@code id}. */
    private static final class SwatchView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int bg, bar, border, accent, accentLight, text, muted, ok;

        SwatchView(Context context, String id) {
            super(context);
            Context themed = new ContextThemeWrapper(context, Themes.style(id, false));
            bg = Themes.color(themed, R.attr.pdBg);
            bar = Themes.color(themed, R.attr.pdSurface);
            border = Themes.color(themed, R.attr.pdBorder);
            accent = Themes.color(themed, R.attr.pdAccent);
            accentLight = Themes.color(themed, R.attr.pdAccentLight);
            text = Themes.color(themed, R.attr.pdText);
            muted = Themes.color(themed, R.attr.pdMuted);
            ok = Themes.color(themed, R.attr.pdOk);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth();
            float h = getHeight();
            float r = 10 * d;
            // fundo com borda
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(bg);
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, r, r, paint);
            // barra de cima
            canvas.save();
            rect.set(0, 0, w, 16 * d);
            canvas.clipRect(rect);
            paint.setColor(bar);
            canvas.drawRoundRect(0, 0, w, 32 * d, r, r, paint);
            canvas.restore();
            paint.setColor(border);
            canvas.drawRect(0, 16 * d - d, w, 16 * d, paint);
            // pontinhos e aba ativa
            paint.setColor(muted);
            canvas.drawCircle(9 * d, 8 * d, 2 * d, paint);
            canvas.drawCircle(16 * d, 8 * d, 2 * d, paint);
            paint.setColor(accent);
            rect.set(w - 30 * d, 6 * d, w - 8 * d, 10 * d);
            canvas.drawRoundRect(rect, 2 * d, 2 * d, paint);
            // linhas de "código"
            float x = 9 * d;
            float y = 24 * d;
            float step = 12 * d;
            line(canvas, x, y, 14 * d, accentLight, 0);
            line(canvas, x + 18 * d, y, 26 * d, text, 0);
            line(canvas, x + 6 * d, y + step, 22 * d, ok, 0);
            line(canvas, x + 6 * d + 26 * d, y + step, 14 * d, muted, 0);
            line(canvas, x + 6 * d, y + 2 * step, 16 * d, text, 0);
            line(canvas, x, y + 3 * step, 8 * d, accentLight, 0);
            // contorno
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d);
            paint.setColor(border);
            rect.set(d / 2, d / 2, w - d / 2, h - d / 2);
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void line(Canvas canvas, float x, float y, float len, int color, float unused) {
            float d = getResources().getDisplayMetrics().density;
            paint.setColor(color);
            rect.set(x, y, x + len, y + 4 * d);
            canvas.drawRoundRect(rect, 2 * d, 2 * d, paint);
        }
    }
}
