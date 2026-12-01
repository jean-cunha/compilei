package com.example.linha.linux;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Um comando rodando dentro do Linux, com entrada pelo teclado.
 *
 * <p>A saída chega em pedaços, não em linhas inteiras: assim um
 * {@code System.out.print("Nome: ")} aparece na hora, antes do Enter.</p>
 */
public class LinuxProcess implements Stoppable {

    /** Avisos do processo. Chamados numa thread de fundo. */
    public interface Listener {
        void onOutput(String text);

        void onExit(int exitCode);
    }

    private final Process process;
    private final OutputStream stdin;
    private volatile boolean killed;

    LinuxProcess(Process process, Listener listener) {
        this.process = process;
        this.stdin = process.getOutputStream();

        Thread reader = new Thread(() -> {
            try (Reader in = new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)) {
                char[] buf = new char[4096];
                int n;
                while ((n = in.read(buf)) != -1) {
                    listener.onOutput(new String(buf, 0, n));
                }
            } catch (IOException ignored) {
                // o processo foi encerrado
            }
            int code;
            try {
                code = process.waitFor();
            } catch (InterruptedException e) {
                code = -1;
            }
            listener.onExit(code);
        }, "linux-process");
        reader.setDaemon(true);
        reader.start();
    }

    /** Envia texto para a entrada do programa (o {@code System.in} dele). */
    public void write(String text) throws IOException {
        stdin.write(text.getBytes(StandardCharsets.UTF_8));
        stdin.flush();
    }

    /** Fecha a entrada: o programa recebe fim de arquivo (como Ctrl+D). */
    public void closeInput() throws IOException {
        stdin.close();
    }

    public boolean isAlive() {
        return process.isAlive();
    }

    public boolean wasKilled() {
        return killed;
    }

    /**
     * Encerra o programa e tudo o que ele abriu.
     *
     * <p>Não basta matar o proot: os processos dentro do Linux (o {@code java},
     * por exemplo) sobrevivem como órfãos. Então a árvore inteira, achada em
     * {@code /proc}, leva SIGKILL. O {@code destroy()} do Android só manda
     * SIGTERM, que o proot ignora.</p>
     */
    @Override
    public void kill() {
        killed = true;
        int root = pidOf(process);
        if (root <= 0) {
            process.destroy();
            return;
        }
        killTree(root);
    }

    /** Mata, com SIGKILL, os descendentes de um processo (filhos primeiro) e depois ele. */
    public static void killTree(int rootPid) {
        List<Integer> tree = new ArrayList<>();
        collectDescendants(rootPid, tree);
        // Filhos primeiro, para nenhum virar órfão no meio do caminho.
        for (int i = tree.size() - 1; i >= 0; i--) {
            android.os.Process.sendSignal(tree.get(i), android.os.Process.SIGNAL_KILL);
        }
        android.os.Process.sendSignal(rootPid, android.os.Process.SIGNAL_KILL);
    }

    /**
     * Ctrl+C: manda SIGINT aos programas que o shell iniciou, sem encerrar o
     * próprio shell. Debaixo do proot, o filho direto do processo raiz é o
     * shell; os netos em diante são os programas dele.
     */
    public void interrupt() {
        int root = pidOf(process);
        if (root <= 0) {
            return;
        }
        List<Integer> tree = new ArrayList<>();
        collectDescendants(root, tree);
        for (int pid : tree) {
            if (parentOf(pid) != root) {
                android.os.Process.sendSignal(pid, 2); // SIGINT
            }
        }
    }

    /** Descendentes de um processo, de cima para baixo. */
    private static void collectDescendants(int parent, List<Integer> out) {
        File[] entries = new File("/proc").listFiles();
        if (entries == null) {
            return;
        }
        for (File entry : entries) {
            String name = entry.getName();
            if (!name.matches("\\d+")) {
                continue;
            }
            int pid = Integer.parseInt(name);
            if (parentOf(pid) == parent) {
                out.add(pid);
                collectDescendants(pid, out);
            }
        }
    }

    /** Lê o PPID em /proc/PID/stat (quarto campo, depois do nome entre parênteses). */
    private static int parentOf(int pid) {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/" + pid + "/stat"))) {
            String line = r.readLine();
            if (line == null) {
                return -1;
            }
            String[] fields = line.substring(line.lastIndexOf(')') + 2).split(" ");
            return Integer.parseInt(fields[1]);
        } catch (IOException | RuntimeException e) {
            return -1;
        }
    }

    /** O Android não tem {@code Process.pid()} público em todas as versões. */
    private static int pidOf(Process p) {
        try {
            return (int) (long) Process.class.getMethod("pid").invoke(p);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // tenta o campo interno
        }
        try {
            Field f = p.getClass().getDeclaredField("pid");
            f.setAccessible(true);
            return f.getInt(p);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }
}
