package com.example.linha.vnc;

import android.graphics.Bitmap;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cliente VNC mínimo (protocolo RFB 3.8) para mostrar a tela virtual do Linux.
 *
 * <p>Só faz o necessário para uma conexão local: sem senha, pixels de 32 bits
 * sem compressão (Raw) e CopyRect. Pela rede local do próprio celular isso é
 * rápido o bastante e evita depender de uma biblioteca.</p>
 *
 * <p>Especificação: RFC 6143.</p>
 */
public class VncClient {

    /** Avisos do cliente. Chamados na thread de rede. */
    public interface Listener {
        /** Parte da tela mudou: hora de redesenhar. */
        void onFrame();

        /** Um retângulo da tela mudou (já aplicado na imagem). */
        default void onRect(int x, int y, int w, int h) {
        }

        /** A conexão caiu ou foi fechada. */
        void onClosed(String reason);
    }

    public static final int BUTTON_LEFT = 1;
    public static final int BUTTON_RIGHT = 4;
    public static final int BUTTON_WHEEL_UP = 8;
    public static final int BUTTON_WHEEL_DOWN = 16;

    private static final int ENCODING_RAW = 0;
    private static final int ENCODING_COPY_RECT = 1;
    private static final int ENCODING_DESKTOP_SIZE = -223;

    private final Listener listener;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private final Object frameLock = new Object();

    private volatile boolean running = true;
    private volatile Socket socket;
    private DataOutputStream out;

    private int width;
    private int height;
    private int[] pixels = new int[0];

    public VncClient(Listener listener) {
        this.listener = listener;
    }

    /**
     * Tenta se conectar até conseguir ou até {@link #close()} ser chamado. O
     * servidor pode demorar para subir (primeira instalação, compilação).
     */
    public void connectInBackground(String host, int port) {
        Thread t = new Thread(() -> {
            String reason = "fechado";
            while (running) {
                Socket s = new Socket();
                try {
                    s.connect(new InetSocketAddress(host, port), 1000);
                    s.setTcpNoDelay(true);
                    socket = s;
                    session(s);
                    reason = "o servidor fechou a tela";
                    break;
                } catch (IOException | RuntimeException e) {
                    closeQuietly(s);
                    if (socket != null) {
                        // Estava conectado e caiu: não tenta de novo.
                        reason = e.getMessage() != null ? e.getMessage() : e.toString();
                        break;
                    }
                    sleep(400);
                }
            }
            running = false;
            listener.onClosed(reason);
        }, "vnc-client");
        t.setDaemon(true);
        t.start();
    }

    public boolean isConnected() {
        Socket s = socket;
        return running && s != null && s.isConnected();
    }

    public void close() {
        running = false;
        closeQuietly(socket);
        writer.shutdownNow();
    }

    /** Largura da tela remota, ou 0 se ainda não conectou. */
    public int getWidth() {
        synchronized (frameLock) {
            return width;
        }
    }

    public int getHeight() {
        synchronized (frameLock) {
            return height;
        }
    }

    /**
     * Copia a tela atual para um Bitmap, criando outro se o tamanho mudou.
     *
     * @return o bitmap preenchido, ou {@code null} se ainda não há tela
     */
    public Bitmap copyFrame(Bitmap reuse) {
        synchronized (frameLock) {
            if (width == 0 || height == 0) {
                return null;
            }
            Bitmap bmp = reuse;
            if (bmp == null || bmp.getWidth() != width || bmp.getHeight() != height) {
                bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            }
            bmp.setPixels(pixels, 0, width, 0, 0, width, height);
            return bmp;
        }
    }

    // ------------------------------------------------------------ entrada

    /** Move o mouse e informa quais botões estão apertados. */
    public void sendPointer(int x, int y, int buttonMask) {
        send(o -> {
            o.writeByte(5);
            o.writeByte(buttonMask);
            o.writeShort(Math.max(0, x));
            o.writeShort(Math.max(0, y));
        });
    }

    /** Aperta ou solta uma tecla (código X11 "keysym"). */
    public void sendKey(int keysym, boolean down) {
        send(o -> {
            o.writeByte(4);
            o.writeByte(down ? 1 : 0);
            o.writeShort(0);
            o.writeInt(keysym);
        });
    }

    /** Aperta e solta. */
    public void typeKey(int keysym) {
        sendKey(keysym, true);
        sendKey(keysym, false);
    }

    private interface Message {
        void write(DataOutputStream o) throws IOException;
    }

    private void send(Message message) {
        if (!isConnected() || writer.isShutdown()) {
            return;
        }
        writer.execute(() -> {
            try {
                synchronized (this) {
                    message.write(out);
                    out.flush();
                }
            } catch (IOException ignored) {
                // a thread de leitura percebe a queda
            }
        });
    }

    // ----------------------------------------------------------- protocolo

    private void session(Socket s) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream(), 64 * 1024));
        synchronized (this) {
            out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
        }

        // 1. Versão
        byte[] version = new byte[12];
        in.readFully(version);
        if (!new String(version, StandardCharsets.US_ASCII).startsWith("RFB 003.")) {
            throw new IOException("Não é um servidor VNC");
        }
        writeSync(o -> o.write("RFB 003.008\n".getBytes(StandardCharsets.US_ASCII)));

        // 2. Segurança: só "None" (1). O servidor só escuta no próprio celular.
        int count = in.readUnsignedByte();
        if (count == 0) {
            throw new IOException("Servidor recusou: " + readString(in));
        }
        boolean hasNone = false;
        for (int i = 0; i < count; i++) {
            if (in.readUnsignedByte() == 1) {
                hasNone = true;
            }
        }
        if (!hasNone) {
            throw new IOException("O servidor exige senha");
        }
        writeSync(o -> o.writeByte(1));
        if (in.readInt() != 0) {
            throw new IOException("Falha na conexão: " + readString(in));
        }

        // 3. Início: tela compartilhada
        writeSync(o -> o.writeByte(1));
        int w = in.readUnsignedShort();
        int h = in.readUnsignedShort();
        skipFully(in, 16); // formato de pixel do servidor: vamos impor o nosso
        readString(in);   // nome da área de trabalho
        resize(w, h);

        // 4. Formato: 32 bits, little-endian, vermelho<<16 | verde<<8 | azul
        writeSync(o -> {
            o.writeByte(0);
            o.write(new byte[3]);
            o.writeByte(32);  // bits por pixel
            o.writeByte(24);  // profundidade
            o.writeByte(0);   // little-endian
            o.writeByte(1);   // cores verdadeiras
            o.writeShort(255);
            o.writeShort(255);
            o.writeShort(255);
            o.writeByte(16);
            o.writeByte(8);
            o.writeByte(0);
            o.write(new byte[3]);
        });
        writeSync(o -> {
            o.writeByte(2);
            o.writeByte(0);
            o.writeShort(3);
            o.writeInt(ENCODING_COPY_RECT);
            o.writeInt(ENCODING_RAW);
            o.writeInt(ENCODING_DESKTOP_SIZE);
        });
        requestUpdate(false);

        // 5. Mensagens do servidor
        while (running) {
            int type = in.readUnsignedByte();
            switch (type) {
                case 0:
                    readFramebufferUpdate(in);
                    listener.onFrame();
                    requestUpdate(true);
                    break;
                case 1: // mapa de cores: não usamos
                    skipFully(in, 1);
                    in.readUnsignedShort();
                    skipFully(in, in.readUnsignedShort() * 6L);
                    break;
                case 2: // campainha
                    break;
                case 3: // área de transferência do servidor
                    skipFully(in, 3);
                    skipFully(in, in.readInt() & 0xffffffffL);
                    break;
                default:
                    throw new IOException("Mensagem VNC desconhecida: " + type);
            }
        }
    }

    private void readFramebufferUpdate(DataInputStream in) throws IOException {
        skipFully(in, 1);
        int rects = in.readUnsignedShort();
        for (int r = 0; r < rects; r++) {
            int x = in.readUnsignedShort();
            int y = in.readUnsignedShort();
            int w = in.readUnsignedShort();
            int h = in.readUnsignedShort();
            int encoding = in.readInt();

            boolean raw = encoding == ENCODING_RAW;
            boolean copy = encoding == ENCODING_COPY_RECT;
            if (raw || copy) {
                int sx = 0;
                int sy = 0;
                if (copy) {
                    sx = in.readUnsignedShort();
                    sy = in.readUnsignedShort();
                }
                if (x + w > width || y + h > height
                        || (copy && (sx + w > width || sy + h > height))) {
                    throw new IOException("Retângulo fora da tela");
                }
                if (raw) {
                    readRaw(in, x, y, w, h);
                } else {
                    copyRect(sx, sy, x, y, w, h);
                }
                listener.onRect(x, y, w, h);
            } else if (encoding == ENCODING_DESKTOP_SIZE) {
                resize(w, h);
            } else {
                throw new IOException("Codificação VNC não suportada: " + encoding);
            }
        }
    }

    private void readRaw(DataInputStream in, int x, int y, int w, int h) throws IOException {
        byte[] row = new byte[w * 4];
        for (int j = 0; j < h; j++) {
            in.readFully(row, 0, w * 4);
            synchronized (frameLock) {
                int base = (y + j) * width + x;
                for (int i = 0; i < w; i++) {
                    int b = row[i * 4] & 0xff;
                    int g = row[i * 4 + 1] & 0xff;
                    int red = row[i * 4 + 2] & 0xff;
                    pixels[base + i] = 0xff000000 | (red << 16) | (g << 8) | b;
                }
            }
        }
    }

    private void copyRect(int sx, int sy, int x, int y, int w, int h) {
        synchronized (frameLock) {
            int[] tmp = new int[w * h];
            for (int j = 0; j < h; j++) {
                System.arraycopy(pixels, (sy + j) * width + sx, tmp, j * w, w);
            }
            for (int j = 0; j < h; j++) {
                System.arraycopy(tmp, j * w, pixels, (y + j) * width + x, w);
            }
        }
    }

    /** Descarta {@code n} bytes; {@code skipBytes} sozinho pode pular menos. */
    private static void skipFully(DataInputStream in, long n) throws IOException {
        while (n > 0) {
            int skipped = in.skipBytes((int) Math.min(n, Integer.MAX_VALUE));
            if (skipped > 0) {
                n -= skipped;
            } else {
                in.readByte();
                n--;
            }
        }
    }

    private void requestUpdate(boolean incremental) throws IOException {
        int w;
        int h;
        synchronized (frameLock) {
            w = width;
            h = height;
        }
        writeSync(o -> {
            o.writeByte(3);
            o.writeByte(incremental ? 1 : 0);
            o.writeShort(0);
            o.writeShort(0);
            o.writeShort(w);
            o.writeShort(h);
        });
    }

    private void resize(int w, int h) {
        synchronized (frameLock) {
            width = w;
            height = h;
            pixels = new int[w * h];
        }
    }

    private void writeSync(Message message) throws IOException {
        synchronized (this) {
            message.write(out);
            out.flush();
        }
    }

    private static String readString(DataInputStream in) throws IOException {
        int len = Math.max(0, in.readInt());
        int keep = Math.min(len, 1 << 16);
        byte[] data = new byte[keep];
        in.readFully(data);
        skipFully(in, len - keep);
        return new String(data, StandardCharsets.UTF_8);
    }

    private static void closeQuietly(Socket s) {
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
                // nada a fazer
            }
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
