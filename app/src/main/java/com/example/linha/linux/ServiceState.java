package com.example.linha.linux;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Estado do {@link LinuxService}: os processos em andamento e se o serviço já
 * foi pedido ao Android. Não usa nada do Android, para dar para testar na JVM.
 *
 * <p>Regra: só se chama {@code startForegroundService} quando o serviço ainda
 * não foi pedido, e só o próprio serviço decide parar (depois de ter chamado
 * {@code startForeground}). Tudo aqui é sincronizado porque as threads que
 * leem a saída dos processos chamam {@link #remove} enquanto a thread
 * principal roda o serviço.</p>
 */
final class ServiceState {

    /**
     * Processos em andamento. A chave é um marcador criado antes do processo;
     * o valor é o processo interativo (que pode ser parado) ou {@code null}
     * para comandos curtos sem entrada (instalações, Git).
     */
    private final Map<Object, Stoppable> running = new IdentityHashMap<>();

    /** O serviço foi pedido e ainda não decidiu parar. */
    private boolean started;

    synchronized void add(Object token) {
        running.put(token, null);
    }

    /** Associa o processo interativo ao marcador, se ele ainda estiver ativo. */
    synchronized void attach(Object token, Stoppable process) {
        if (running.containsKey(token)) {
            running.put(token, process);
        }
    }

    synchronized void remove(Object token) {
        running.remove(token);
    }

    synchronized int count() {
        return running.size();
    }

    /**
     * Diz se é preciso chamar {@code startForegroundService} agora. Se sim, já
     * marca o serviço como pedido, para que só uma thread faça o pedido.
     */
    synchronized boolean needsStart() {
        if (!running.isEmpty() && !started) {
            started = true;
            return true;
        }
        return false;
    }

    /** O Android recusou o pedido: o próximo processo tenta de novo. */
    synchronized void startFailed() {
        started = false;
    }

    /**
     * Chamado pelo serviço para saber quantos processos mostrar. Se não houver
     * nenhum, o serviço vai parar: marca como não pedido na mesma trava, para
     * que um processo que comece logo depois peça o serviço de novo.
     */
    synchronized int checkIn() {
        int n = running.size();
        if (n == 0) {
            started = false;
        }
        return n;
    }

    /** O serviço foi destruído. */
    synchronized void stopped() {
        started = false;
    }

    synchronized boolean isStarted() {
        return started;
    }

    /** Processos interativos que o botão "Parar tudo" deve matar. */
    synchronized List<Stoppable> attached() {
        List<Stoppable> list = new ArrayList<>();
        for (Stoppable p : running.values()) {
            if (p != null) {
                list.add(p);
            }
        }
        return list;
    }
}
