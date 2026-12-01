package com.example.linha.ui;

import android.content.Context;

import com.example.linha.linux.LinuxProcess;
import com.example.linha.linux.ProotEnvironment;
import com.example.linha.project.Database;
import com.example.linha.project.Git;

import java.io.IOException;

/**
 * Segura o servidor MariaDB fora da tela: ele continua ligado quando a tela do
 * banco fecha. O processo já fica no serviço, então "Parar tudo" também o mata.
 */
final class DatabaseServer {

    interface Listener {
        /** Servidor pronto (usuário e banco de teste criados). */
        void onReady();

        /** O servidor não ligou; recebe as últimas linhas do registro. */
        void onFailed(String tail);

        /** O servidor parou depois de ter ligado. */
        void onStopped();
    }

    enum State { STOPPED, STARTING, RUNNING }

    private static final int MAX_LOG = 20_000;
    private static final DatabaseServer INSTANCE = new DatabaseServer();

    static DatabaseServer get() {
        return INSTANCE;
    }

    private final StringBuilder log = new StringBuilder();
    private volatile State state = State.STOPPED;
    private volatile LinuxProcess process;
    private volatile Listener listener;
    private volatile boolean stopRequested;

    private DatabaseServer() {
    }

    State state() {
        return state;
    }

    boolean isRunning() {
        return state == State.RUNNING;
    }

    /** Troca quem recebe os avisos (a tela ao abrir e ao fechar). */
    void setListener(Listener l) {
        listener = l;
    }

    synchronized String log() {
        return log.toString();
    }

    private synchronized void append(String text) {
        log.append(text);
        if (log.length() > MAX_LOG) {
            log.delete(0, log.length() - MAX_LOG);
        }
    }

    private synchronized String tail(int lines) {
        String[] all = log.toString().split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(0, all.length - lines); i < all.length; i++) {
            sb.append(all[i]).append('\n');
        }
        return sb.toString().trim();
    }

    /** Liga o servidor. Não faz nada se ele já está ligando ou ligado. */
    synchronized void start(Context context, Listener l) {
        if (state != State.STOPPED) {
            return;
        }
        listener = l;
        state = State.STARTING;
        stopRequested = false;
        log.setLength(0);
        ProotEnvironment linux = new ProotEnvironment(context.getApplicationContext());
        LinuxProcess p;
        try {
            p = linux.start(Database.startServerCommand(), new LinuxProcess.Listener() {
                @Override
                public void onOutput(String text) {
                    append(text);
                }

                @Override
                public void onExit(int exitCode) {
                    State before = state;
                    state = State.STOPPED;
                    process = null;
                    Listener cb = listener;
                    if (cb != null) {
                        if (before == State.RUNNING || stopRequested) {
                            cb.onStopped();
                        } else {
                            cb.onFailed(tail(30));
                        }
                    }
                }
            });
        } catch (IOException e) {
            state = State.STOPPED;
            append(e.toString());
            if (l != null) {
                l.onFailed(e.toString());
            }
            return;
        }
        process = p;
        Thread waiter = new Thread(() -> waitUntilReady(linux, p), "db-wait");
        waiter.setDaemon(true);
        waiter.start();
    }

    private void waitUntilReady(ProotEnvironment linux, LinuxProcess p) {
        try {
            // A instalação na primeira vez demora: espera o aviso de que vai ligar.
            long limit = System.currentTimeMillis() + 15 * 60_000L;
            while (p.isAlive() && !log().contains("Ligando o MariaDB")
                    && System.currentTimeMillis() < limit) {
                Thread.sleep(500);
            }
            for (int i = 0; i < 60 && p.isAlive(); i++) {
                if (linux.run(Database.pingCommand(), line -> { }) == 0) {
                    int code = linux.run("mariadb --socket=" + Database.SOCKET + " -u root -e "
                            + Git.quote(Database.setupUsersSql()), this::append);
                    if (code != 0 && p.isAlive()) {
                        append("\nNão consegui criar o usuário app.\n");
                        p.kill();
                        return;
                    }
                    state = State.RUNNING;
                    Listener cb = listener;
                    if (cb != null) {
                        cb.onReady();
                    }
                    return;
                }
                Thread.sleep(500);
            }
            if (p.isAlive()) {
                append("\nO servidor demorou demais para responder.\n");
                p.kill();
            }
        } catch (IOException | InterruptedException e) {
            append("\n" + e + "\n");
            p.kill();
        }
    }

    /** Desliga com calma; se em 10 segundos não acabar, mata o processo. */
    void stop(Context context) {
        LinuxProcess p = process;
        if (p == null) {
            return;
        }
        stopRequested = true;
        ProotEnvironment linux = new ProotEnvironment(context.getApplicationContext());
        Thread t = new Thread(() -> {
            try {
                linux.run(Database.stopCommand(), line -> { });
            } catch (IOException | InterruptedException ignored) {
                // cai no kill abaixo
            }
            long limit = System.currentTimeMillis() + 10_000;
            while (p.isAlive() && System.currentTimeMillis() < limit) {
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    break;
                }
            }
            if (p.isAlive()) {
                p.kill();
            }
        }, "db-stop");
        t.setDaemon(true);
        t.start();
    }
}
