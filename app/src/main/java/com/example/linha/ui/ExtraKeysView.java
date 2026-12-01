package com.example.linha.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.linha.R;
import com.termux.terminal.KeyHandler;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;
import com.termux.view.TerminalView;

/**
 * Linha de teclas que o teclado do celular não tem: ESC, TAB, CTRL, ALT, setas
 * e alguns símbolos. CTRL e ALT valem para uma tecla só.
 */
public class ExtraKeysView extends HorizontalScrollView {

    private static final long REPEAT_DELAY_MS = 400;
    private static final long REPEAT_MS = 80;

    private static final int ESC = -1;
    private static final int CTRL = -2;
    private static final int ALT = -3;

    private final LinearLayout row;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TextView ctrlButton;
    private final TextView altButton;
    private TerminalView terminal;
    private boolean ctrl;
    private boolean alt;

    public ExtraKeysView(Context context) {
        this(context, null);
    }

    public ExtraKeysView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setHorizontalScrollBarEnabled(false);
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        addView(row, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        addKey("ESC", ESC, 0);
        addKey("TAB", KeyEvent.KEYCODE_TAB, 0);
        ctrlButton = addKey("CTRL", CTRL, 0);
        altButton = addKey("ALT", ALT, 0);
        addKey("←", KeyEvent.KEYCODE_DPAD_LEFT, 0);
        addKey("↑", KeyEvent.KEYCODE_DPAD_UP, 0);
        addKey("↓", KeyEvent.KEYCODE_DPAD_DOWN, 0);
        addKey("→", KeyEvent.KEYCODE_DPAD_RIGHT, 0);
        addKey("HOME", KeyEvent.KEYCODE_MOVE_HOME, 0);
        addKey("END", KeyEvent.KEYCODE_MOVE_END, 0);
        addKey("PGUP", KeyEvent.KEYCODE_PAGE_UP, 0);
        addKey("PGDN", KeyEvent.KEYCODE_PAGE_DOWN, 0);
        addKey("-", 0, '-');
        addKey("/", 0, '/');
        addKey("|", 0, '|');
        addKey("~", 0, '~');
    }

    /** Liga a barra ao terminal que recebe as teclas. */
    public void bind(TerminalView view) {
        terminal = view;
    }

    public boolean isCtrl() {
        return ctrl;
    }

    public boolean isAlt() {
        return alt;
    }

    /** Desliga CTRL e ALT (valem para uma tecla só). */
    public void clearOnce() {
        ctrl = false;
        alt = false;
        paint();
    }

    private TextView addKey(String label, int code, int codePoint) {
        TextView v = new TextView(getContext());
        v.setText(label);
        v.setGravity(Gravity.CENTER);
        v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        v.setTextSize(13);
        v.setMinWidth((int) (48 * getResources().getDisplayMetrics().density));
        int pad = (int) (10 * getResources().getDisplayMetrics().density);
        v.setPadding(pad, 0, pad, 0);
        v.setTextColor(Themes.color(getContext(), R.attr.pdText));
        v.setOnTouchListener(new KeyTouch(code, codePoint));
        row.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        return v;
    }

    private void paint() {
        int on = Themes.color(getContext(), R.attr.pdSelected);
        ctrlButton.setBackgroundColor(ctrl ? on : Color.TRANSPARENT);
        altButton.setBackgroundColor(alt ? on : Color.TRANSPARENT);
    }

    private void fire(int code, int codePoint) {
        if (code == CTRL) {
            ctrl = !ctrl;
            paint();
            return;
        }
        if (code == ALT) {
            alt = !alt;
            paint();
            return;
        }
        TerminalView view = terminal;
        TerminalSession session = view == null ? null : view.getCurrentSession();
        TerminalEmulator emu = session == null ? null : session.getEmulator();
        if (emu == null) {
            return;
        }
        if (codePoint != 0) {
            view.inputCodePoint(codePoint, ctrl, alt);
        } else if (code == ESC) {
            session.write("\u001b");
        } else {
            int mods = (ctrl ? KeyHandler.KEYMOD_CTRL : 0) | (alt ? KeyHandler.KEYMOD_ALT : 0);
            String text = KeyHandler.getCode(code, mods, emu.isCursorKeysApplicationMode(),
                    emu.isKeypadApplicationMode());
            if (text != null) {
                session.write(text);
            }
        }
        clearOnce();
    }

    /** Toque curto manda a tecla; segurar repete a cada 80 ms. */
    private final class KeyTouch implements View.OnTouchListener {
        private final int code;
        private final int codePoint;
        private boolean repeating;
        private final Runnable repeat = new Runnable() {
            @Override
            public void run() {
                repeating = true;
                fire(code, codePoint);
                handler.postDelayed(this, REPEAT_MS);
            }
        };

        KeyTouch(int code, int codePoint) {
            this.code = code;
            this.codePoint = codePoint;
        }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            boolean toggle = code == CTRL || code == ALT;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    repeating = false;
                    v.setPressed(true);
                    if (!toggle) {
                        handler.postDelayed(repeat, REPEAT_DELAY_MS);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    handler.removeCallbacks(repeat);
                    v.setPressed(false);
                    if (!repeating) {
                        fire(code, codePoint);
                    }
                    repeating = false;
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(repeat);
                    v.setPressed(false);
                    repeating = false;
                    return true;
                default:
                    return true;
            }
        }
    }
}
