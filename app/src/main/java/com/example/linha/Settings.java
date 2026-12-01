package com.example.linha;

import android.content.Context;
import android.content.SharedPreferences;

/** Preferências do usuário. */
public final class Settings {

    public static final int DEFAULT_MEMORY_MB = 256;
    public static final int MIN_MEMORY_MB = 32;
    public static final int MAX_MEMORY_MB = 2048;

    private static final String FILE = "settings";
    private static final String KEY_MEMORY = "max_memory_mb";
    private static final String KEY_FONT = "editor_font_sp";
    private static final String KEY_TOUCHPAD = "vnc_touchpad";

    public static final int DEFAULT_FONT_SP = 14;
    public static final int MIN_FONT_SP = 10;
    public static final int MAX_FONT_SP = 28;

    private Settings() {
    }

    /** Memória máxima de cada programa executado, passada ao Java com -Xmx (decisão 009). */
    public static int getMaxMemoryMb(Context context) {
        return prefs(context).getInt(KEY_MEMORY, DEFAULT_MEMORY_MB);
    }

    public static void setMaxMemoryMb(Context context, int mb) {
        int clamped = Math.max(MIN_MEMORY_MB, Math.min(MAX_MEMORY_MB, mb));
        prefs(context).edit().putInt(KEY_MEMORY, clamped).apply();
    }

    /**
     * Lê a memória digitada pelo usuário e limita ao intervalo permitido.
     *
     * @throws NumberFormatException se o texto não for só dígitos
     */
    public static int parseMemoryMb(String text) {
        String t = text == null ? "" : text.trim();
        if (!t.matches("[0-9]+")) {
            throw new NumberFormatException("Não é um número: " + t);
        }
        if (t.length() > 6) {
            return MAX_MEMORY_MB;
        }
        return Math.max(MIN_MEMORY_MB, Math.min(MAX_MEMORY_MB, Integer.parseInt(t)));
    }

    /** Tamanho da letra do editor, em sp. */
    public static int getFontSp(Context context) {
        return prefs(context).getInt(KEY_FONT, DEFAULT_FONT_SP);
    }

    public static void setFontSp(Context context, int sp) {
        int clamped = Math.max(MIN_FONT_SP, Math.min(MAX_FONT_SP, sp));
        prefs(context).edit().putInt(KEY_FONT, clamped).apply();
    }

    /** Tela virtual: mouse em modo touchpad (padrão) ou toque direto. */
    public static boolean isTouchpad(Context context) {
        return prefs(context).getBoolean(KEY_TOUCHPAD, true);
    }

    public static void setTouchpad(Context context, boolean touchpad) {
        prefs(context).edit().putBoolean(KEY_TOUCHPAD, touchpad).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
