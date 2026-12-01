package com.example.linha.linux;

import java.io.File;
import java.io.IOException;

/**
 * Ambiente Linux onde a IDE compila e executa código.
 *
 * <p>O resto do app só conversa com esta interface. Assim, trocar o proot por
 * outra solução no futuro não exige reescrever as telas (decisão 004).</p>
 */
public interface LinuxEnvironment {

    /** Recebe a saída de um comando, linha por linha. */
    interface OutputListener {
        void onLine(String line);
    }

    /** Diz se o sistema de arquivos do Linux já foi baixado e extraído. */
    boolean isInstalled();

    /**
     * Baixa e extrai o Linux. Bloqueia a thread até terminar, então chame fora
     * da thread principal.
     */
    void install(OutputListener out) throws IOException;

    /**
     * Executa um comando de shell dentro do Linux e espera ele terminar.
     *
     * @param command comando passado para {@code /bin/sh -c}
     * @param out     recebe a saída padrão e a de erro, misturadas
     * @return código de saída do comando (0 = sucesso)
     */
    int run(String command, OutputListener out) throws IOException, InterruptedException;

    /**
     * Inicia um comando interativo: dá para escrever na entrada dele e
     * encerrá-lo antes do fim.
     */
    LinuxProcess start(String command, LinuxProcess.Listener listener) throws IOException;

    /** Pasta de projetos vista pelo Android. */
    File getProjectsDir();

    /** Caminho, dentro do Linux, de um arquivo que está na pasta de projetos. */
    String toLinuxPath(File file);
}
