package com.example.linha.linux;

/** Algo que o botão "Parar tudo" do serviço sabe encerrar. */
public interface Stoppable {
    void kill();
}
