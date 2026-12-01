package com.example.linha.ui;

import android.os.Handler;
import android.os.Looper;

/**
 * Junta a saída de um processo e entrega na thread da tela no máximo a cada
 * 50 ms. Sem isso, um programa que imprime sem parar trava a tela (ANR).
 */
final class OutputBatcher {

    interface Sink {
        /** Chamado na thread da tela, com tudo o que chegou desde a última vez. */
        void onFlush(String text);
    }

    private static final long INTERVAL_MS = 50;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final StringBuilder pending = new StringBuilder();
    private final Sink sink;
    private boolean scheduled;
    private final Runnable flushTask = this::flush;

    OutputBatcher(Sink sink) {
        this.sink = sink;
    }

    /** Pode ser chamado de qualquer thread. */
    void add(String text) {
        synchronized (pending) {
            pending.append(text);
            if (scheduled) {
                return;
            }
            scheduled = true;
        }
        handler.postDelayed(flushTask, INTERVAL_MS);
    }

    /** Entrega já o que está pendente. Só na thread da tela. */
    void flush() {
        handler.removeCallbacks(flushTask);
        String text;
        synchronized (pending) {
            text = pending.toString();
            pending.setLength(0);
            scheduled = false;
        }
        if (!text.isEmpty()) {
            sink.onFlush(text);
        }
    }

    /** Descarta o que está pendente. Só na thread da tela. */
    void discard() {
        handler.removeCallbacks(flushTask);
        synchronized (pending) {
            pending.setLength(0);
            scheduled = false;
        }
    }
}
