package com.example.linha.linux;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.linha.R;

/**
 * Serviço em primeiro plano que fica ativo enquanto houver algum processo do
 * Linux rodando (decisão 008).
 *
 * <p>Com a notificação fixa, o Android trata o app como em uso e não o encerra
 * quando você troca de app: o programa, o terminal ou o Claude continuam
 * rodando. Quando o último processo termina, o serviço e a notificação somem.</p>
 *
 * <p>Os processos se registram com {@link #begin} e {@link #end}, feitos pelo
 * {@link ProotEnvironment}; as telas não precisam saber deste serviço.</p>
 */
public class LinuxService extends Service {

    private static final String CHANNEL = "linux_ativo";
    private static final int NOTIFICATION_ID = 1;
    private static final String ACTION_STOP_ALL = "com.example.linha.STOP_ALL";

    /** Processos em andamento e se o serviço já foi pedido ao Android. */
    private static final ServiceState STATE = new ServiceState();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Instância viva do serviço. Só lida e escrita na thread principal. */
    private static LinuxService instance;

    /** Id do último pedido entregue a {@link #onStartCommand}. */
    private int lastStartId;
    /** O Android já aceitou parar esta instância. */
    private boolean stopping;

    /** Avisa que um processo vai começar. Devolve o marcador para {@link #end}. */
    static Object begin(Context context) {
        Object token = new Object();
        STATE.add(token);
        update(context);
        return token;
    }

    /** Associa o processo interativo ao marcador, para o botão "Parar tudo". */
    static void attach(Object token, Stoppable process) {
        STATE.attach(token, process);
    }

    /** Avisa que o processo terminou. */
    static void end(Context context, Object token) {
        STATE.remove(token);
        update(context);
    }

    /**
     * Liga o serviço se preciso; senão avisa a instância viva para atualizar a
     * contagem ou parar.
     *
     * <p>Nunca chamamos {@code stopService} daqui: se o serviço foi pedido com
     * {@code startForegroundService} e ainda não chamou {@code startForeground}
     * (comando curto, como um git), pará-lo de fora derruba o app com
     * ForegroundServiceDidNotStartInTimeException. Só o serviço se para.</p>
     */
    private static void update(Context context) {
        if (STATE.needsStart()) {
            Context app = context.getApplicationContext();
            try {
                ContextCompat.startForegroundService(app, new Intent(app, LinuxService.class));
            } catch (RuntimeException e) {
                // O Android pode recusar iniciar com o app em segundo plano. O
                // processo segue rodando; só fica sem a proteção da notificação.
                STATE.startFailed();
            }
            // Se deu certo, onStartCommand mostra a contagem (ou para, se já for 0).
            return;
        }
        // Já pedido: a instância (se já existe) confere a contagem na thread
        // principal. Se ainda não existe, o onStartCommand pendente confere.
        MAIN.post(LinuxService::refreshInstance);
    }

    private static void refreshInstance() {
        if (instance != null) {
            instance.refresh();
        }
    }

    // ---------------------------------------------------------------- serviço

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        // O mais cedo possível: o Android exige startForeground depois do pedido.
        startForeground(NOTIFICATION_ID, buildNotification(STATE.count()));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        lastStartId = startId;
        if (intent != null && ACTION_STOP_ALL.equals(intent.getAction())) {
            stopAll();
        }
        // Cada startForegroundService exige um startForeground nesta instância,
        // mesmo que a contagem já tenha chegado a 0: primeiro mostra, depois para.
        int n = STATE.checkIn();
        startForeground(NOTIFICATION_ID, buildNotification(n));
        if (n == 0) {
            stopNow();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
        }
        if (!stopping) {
            // Parado sem ter decidido (pelo sistema): o próximo processo pede de novo.
            // Se fomos nós que paramos, o estado já foi zerado em checkIn e um
            // pedido novo, feito depois disso, não pode ser apagado aqui.
            STATE.stopped();
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /** Atualiza a contagem da notificação ou para, se não há mais processos. */
    private void refresh() {
        if (stopping) {
            return;
        }
        int n = STATE.checkIn();
        if (n > 0) {
            startForeground(NOTIFICATION_ID, buildNotification(n));
        } else {
            stopNow();
        }
    }

    private void stopNow() {
        stopForeground(STOP_FOREGROUND_REMOVE);
        // Com o id do último pedido entregue: se chegou um pedido depois (um
        // processo novo), o Android não para e esse pedido cai em onStartCommand,
        // que mostra a notificação de novo. Assim nenhum início se perde.
        stopping = stopSelfResult(lastStartId);
    }

    private void stopAll() {
        for (Stoppable p : STATE.attached()) {
            p.kill();
        }
    }

    /**
     * Cria o canal da notificação. Chame com uma tela aberta: no Android 13+,
     * é nesse momento que o sistema pergunta se o app pode mostrar notificações
     * (o app mira o SDK 28 e não pode pedir a permissão diretamente).
     */
    public static void createChannel(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    context.getString(R.string.service_channel), NotificationManager.IMPORTANCE_LOW);
            channel.setDescription(context.getString(R.string.service_channel_description));
            nm.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(int running) {
        createChannel(this);

        // Tocar na notificação volta para o app onde ele estava.
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        PendingIntent openPending = open == null ? null : PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent stop = new Intent(this, LinuxService.class).setAction(ACTION_STOP_ALL);
        PendingIntent stopPending = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.service_title))
                .setContentText(getResources().getQuantityString(R.plurals.service_running,
                        running, running))
                .setContentIntent(openPending)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null,
                        getString(R.string.service_stop_all), stopPending).build())
                .build();
    }
}
