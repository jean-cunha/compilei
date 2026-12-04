package com.example.linha.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.example.linha.R;

/**
 * Janela de andamento das importações: barra sem fim, o arquivo atual e o
 * botão Cancelar. Pode ser atualizada de qualquer thread.
 */
final class ImportProgress {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AlertDialog dialog;
    private final TextView text;
    private volatile boolean cancelled;
    private volatile long lastUpdate;

    ImportProgress(Context context, int title) {
        int dp = Math.round(context.getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(24 * dp, 16 * dp, 24 * dp, 8 * dp);
        ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        box.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        text = new TextView(context);
        text.setSingleLine(true);
        text.setPadding(0, 12 * dp, 0, 0);
        box.addView(text);
        dialog = new AlertDialog.Builder(context)
                .setTitle(title)
                .setView(box)
                .setCancelable(false)
                .setNegativeButton(R.string.import_cancel, (d, w) -> cancelled = true)
                .create();
    }

    void show() {
        dialog.show();
    }

    /** Atualiza o texto (no máximo umas 8 vezes por segundo). */
    void update(String message) {
        long now = System.currentTimeMillis();
        if (now - lastUpdate < 120) {
            return;
        }
        lastUpdate = now;
        handler.post(() -> text.setText(message));
    }

    boolean isCancelled() {
        return cancelled;
    }

    void dismiss() {
        handler.post(() -> {
            if (dialog.isShowing()) {
                dialog.dismiss();
            }
        });
    }
}
