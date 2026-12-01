package com.example.linha.ui;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.linha.R;
import com.example.linha.Settings;

/** Caixas de diálogo usadas em mais de uma tela. */
final class Dialogs {

    interface TextCallback {
        void onText(String text);
    }

    private Dialogs() {
    }

    /** Pede um texto ao usuário. */
    static void askText(Context context, int title, int hint, String initial, TextCallback callback) {
        EditText input = new EditText(context);
        input.setHint(hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (initial != null) {
            input.setText(initial);
            input.setSelection(initial.length());
        }
        new AlertDialog.Builder(context)
                .setTitle(title)
                .setView(padded(context, input))
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String text = input.getText().toString().trim();
                    if (!text.isEmpty()) {
                        callback.onText(text);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        input.requestFocus();
    }

    /** Pergunta "tem certeza?" antes de algo que não dá para desfazer. */
    static void confirm(Context context, String message, Runnable onYes) {
        new AlertDialog.Builder(context)
                .setMessage(message)
                .setPositiveButton(R.string.delete, (d, w) -> onYes.run())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** Configura a memória máxima dos programas (decisão 009). */
    static void editMemory(Context context) {
        EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(Settings.getMaxMemoryMb(context)));
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(context)
                .setTitle(R.string.action_memory)
                .setMessage(context.getString(R.string.memory_help,
                        Settings.MIN_MEMORY_MB, Settings.MAX_MEMORY_MB))
                .setView(padded(context, input))
                .setPositiveButton(R.string.ok, (d, w) -> {
                    try {
                        int mb = Settings.parseMemoryMb(input.getText().toString());
                        Settings.setMaxMemoryMb(context, mb);
                        Toast.makeText(context, context.getString(R.string.memory_saved,
                                Settings.getMaxMemoryMb(context)), Toast.LENGTH_SHORT).show();
                    } catch (NumberFormatException e) {
                        Toast.makeText(context, R.string.memory_invalid, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    static void error(Context context, Exception e) {
        String msg = e.getMessage() != null ? e.getMessage() : e.toString();
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show();
    }

    private static FrameLayout padded(Context context, EditText input) {
        FrameLayout box = new FrameLayout(context);
        int pad = Math.round(20 * context.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        return box;
    }
}
