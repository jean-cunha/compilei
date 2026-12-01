package com.example.linha.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.Toast;

import com.example.linha.R;
import com.example.linha.linux.LinuxProcess;
import com.example.linha.linux.ProotEnvironment;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Registro das sessões do terminal. Um só no processo: as sessões continuam
 * vivas quando a tela fecha ou gira, e o serviço segura o app (decisão 026).
 */
final class TerminalSessions implements TerminalSessionClient {

    static final class Entry {
        final String key;
        String title;
        final TerminalSession session;
        Object token;
        boolean finished;
        /** Comando do Linux que abriu a sessão; serve para "Abrir de novo". */
        String command;

        Entry(String key, String title, TerminalSession session) {
            this.key = key;
            this.title = title;
            this.session = session;
        }
    }

    interface Listener {
        void onFinished(Entry e);

        void onTitle(Entry e);
    }

    private static final TerminalSessions INSTANCE = new TerminalSessions();

    static TerminalSessions get() {
        return INSTANCE;
    }

    private final List<Entry> entries = new ArrayList<>();
    private Context app;
    private ProotEnvironment linux;
    private TerminalView view;
    private Listener listener;

    private TerminalSessions() {
    }

    /** Sessão com esta chave (viva, ou terminada e ainda não fechada). */
    Entry find(String key) {
        for (Entry e : entries) {
            if (e.key.equals(key)) {
                return e;
            }
        }
        return null;
    }

    Entry findBySession(TerminalSession s) {
        for (Entry e : entries) {
            if (e.session == s) {
                return e;
            }
        }
        return null;
    }

    List<Entry> all() {
        return new ArrayList<>(entries);
    }

    /** Cria a sessão. Chame na thread principal: a TerminalSession cria um Handler. */
    Entry create(Context ctx, String key, String title, String linuxShellCommand) throws IOException {
        app = ctx.getApplicationContext();
        linux = new ProotEnvironment(app);
        linux.writeProfile();
        ProotEnvironment.PtyCommand p = linux.ptyCommand(linuxShellCommand);
        TerminalSession s = new TerminalSession(p.executable, p.cwd, p.args, p.env, 3000, this);
        Entry e = new Entry(key, title, s);
        e.command = linuxShellCommand;
        e.token = linux.registerExternal(() -> {
            int pid = s.getPid();
            if (pid > 0) {
                LinuxProcess.killTree(pid);
            }
            s.finishIfRunning();
        });
        entries.add(e);
        return e;
    }

    /** Mata a sessão, tira do serviço e esquece. */
    void close(Entry e) {
        int pid = e.session.getPid();
        if (!e.finished) {
            if (pid > 0) {
                LinuxProcess.killTree(pid);
            }
            e.session.finishIfRunning();
        }
        release(e);
        entries.remove(e);
    }

    private void release(Entry e) {
        Object token = e.token;
        e.token = null;
        if (token != null && linux != null) {
            linux.unregisterExternal(token);
        }
    }

    void attach(TerminalView v, Listener l) {
        view = v;
        listener = l;
    }

    void detach(TerminalView v) {
        if (view == v) {
            view = null;
            listener = null;
        }
    }

    // ------------------------------------------------- TerminalSessionClient

    @Override
    public void onTextChanged(TerminalSession changedSession) {
        TerminalView v = view;
        if (v != null && v.getCurrentSession() == changedSession) {
            v.onScreenUpdated();
        }
    }

    @Override
    public void onTitleChanged(TerminalSession changedSession) {
        Entry e = findBySession(changedSession);
        if (e != null && listener != null) {
            listener.onTitle(e);
        }
    }

    @Override
    public void onSessionFinished(TerminalSession finishedSession) {
        Entry e = findBySession(finishedSession);
        if (e == null) {
            return;
        }
        e.finished = true;
        release(e);
        Listener l = listener;
        if (l != null) {
            l.onFinished(e);
        }
    }

    @Override
    public void onCopyTextToClipboard(TerminalSession session, String text) {
        if (app == null) {
            return;
        }
        ClipboardManager cm = (ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("terminal", text));
            Toast.makeText(app, R.string.term_copied, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onPasteTextFromClipboard(TerminalSession session) {
        if (app == null || session == null || session.getEmulator() == null) {
            return;
        }
        ClipboardManager cm = (ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip()) {
            return;
        }
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            return;
        }
        CharSequence text = clip.getItemAt(0).coerceToText(app);
        if (text != null && text.length() > 0) {
            session.getEmulator().paste(text.toString());
        }
    }

    @Override
    public void onBell(TerminalSession session) {
    }

    @Override
    public void onColorsChanged(TerminalSession session) {
    }

    @Override
    public void onTerminalCursorStateChange(boolean state) {
    }

    @Override
    public Integer getTerminalCursorStyle() {
        return null;
    }

    @Override
    public void logError(String tag, String message) {
    }

    @Override
    public void logWarn(String tag, String message) {
    }

    @Override
    public void logInfo(String tag, String message) {
    }

    @Override
    public void logDebug(String tag, String message) {
    }

    @Override
    public void logVerbose(String tag, String message) {
    }

    @Override
    public void logStackTraceWithMessage(String tag, String message, Exception e) {
    }

    @Override
    public void logStackTrace(String tag, Exception e) {
    }
}
