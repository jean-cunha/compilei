package com.example.linha.ui;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.TypedValue;

import androidx.appcompat.app.AlertDialog;

import com.example.linha.R;

/** Temas do app: Roxo (padrão), Verde e Claro. A escolha fica nas preferências. */
public final class Themes {

    public static final String PURPLE = "roxo";
    public static final String GREEN = "verde";
    public static final String LIGHT = "claro";

    private static final String PREFS = "settings";
    private static final String KEY = "theme";

    private Themes() {
    }

    /** Valor desconhecido ou nulo vira o tema padrão (roxo). */
    static String normalize(String id) {
        if (GREEN.equals(id) || LIGHT.equals(id)) {
            return id;
        }
        return PURPLE;
    }

    public static String current(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return normalize(prefs.getString(KEY, null));
    }

    public static boolean isLight(Context context) {
        return LIGHT.equals(current(context));
    }

    /** Estilo do tema; {@code noActionBar} é para telas com barra própria. */
    static int style(String id, boolean noActionBar) {
        switch (normalize(id)) {
            case GREEN:
                return noActionBar ? R.style.Theme_Compilei_Green_NoActionBar : R.style.Theme_Compilei_Green;
            case LIGHT:
                return noActionBar ? R.style.Theme_Compilei_Light_NoActionBar : R.style.Theme_Compilei_Light;
            default:
                return noActionBar ? R.style.Theme_Compilei_Purple_NoActionBar : R.style.Theme_Compilei_Purple;
        }
    }

    /** Todos os temas, na ordem em que aparecem nos seletores. */
    public static String[] all() {
        return new String[]{PURPLE, GREEN, LIGHT};
    }

    /** Nome do tema para mostrar ao usuário. */
    public static String label(Context context, String id) {
        switch (normalize(id)) {
            case GREEN:
                return context.getString(R.string.theme_green);
            case LIGHT:
                return context.getString(R.string.theme_light);
            default:
                return context.getString(R.string.theme_purple);
        }
    }

    /** Grava o tema escolhido; quem chama recria a tela. */
    public static void set(Context context, String id) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, normalize(id)).apply();
    }

    /** Cor de um atributo do tema, como {@code R.attr.pdBg}. */
    public static int color(Context context, int attrRes) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(attrRes, value, true);
        return value.data;
    }

    /** Cores do terminal: {texto, fundo, cursor}. */
    public static int[] terminalColors(Context context) {
        if (isLight(context)) {
            return new int[]{0xFF0F1720, 0xFFF4F6F8, 0xFF0B9A63};
        }
        return new int[]{color(context, R.attr.pdText), color(context, R.attr.pdBg),
                color(context, R.attr.pdAccent)};
    }

    /** Mostra a lista de temas; ao escolher outro, grava e chama {@code onChanged}. */
    public static void choose(Activity activity, Runnable onChanged) {
        String[] ids = {PURPLE, GREEN, LIGHT};
        String[] labels = {
                activity.getString(R.string.theme_purple),
                activity.getString(R.string.theme_green),
                activity.getString(R.string.theme_light)};
        String now = current(activity);
        int checked = 0;
        for (int i = 0; i < ids.length; i++) {
            if (ids[i].equals(now)) {
                checked = i;
            }
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.theme_title)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    if (!ids[which].equals(now)) {
                        set(activity, ids[which]);
                        if (onChanged != null) {
                            onChanged.run();
                        }
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
