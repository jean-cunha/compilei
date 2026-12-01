package com.example.linha.ui;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.linha.R;
import com.example.linha.linux.ProotEnvironment;
import com.example.linha.project.TerminalLinks;
import com.termux.terminal.TerminalColors;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TextStyle;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Terminal do Linux de verdade (decisão 026): a TerminalView do Termux com um
 * pseudo-terminal, ligada ao shell do Alpine. Vim, nano, top e cores funcionam.
 * As sessões ficam em {@link TerminalSessions} e continuam quando a tela fecha.
 */
public class TerminalActivity extends BaseActivity implements TerminalSessions.Listener {

    /** Pasta (caminho do Android) onde o terminal começa; opcional. */
    public static final String EXTRA_DIR = "dir";
    /** Comando do Linux a rodar no lugar do shell; opcional. */
    public static final String EXTRA_COMMAND = "command";
    /** Chave da sessão: abrir de novo com a mesma chave religa a sessão viva. */
    public static final String EXTRA_KEY = "key";
    /** Título da tela; opcional. */
    public static final String EXTRA_TITLE = "title";

    private static final String PREFS = "terminal";
    private static final int MIN_SP = 8;
    private static final int MAX_SP = 32;

    private TerminalView view;
    private ExtraKeysView extraKeys;
    private View finishedBar;
    private TextView finishedText;
    private TerminalSessions.Entry current;
    private int fontSp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_terminal);

        view = findViewById(R.id.term_view);
        extraKeys = findViewById(R.id.extra_keys);
        finishedBar = findViewById(R.id.term_finished_bar);
        finishedText = findViewById(R.id.term_finished_text);
        extraKeys.bind(view);

        ProotEnvironment linux = new ProotEnvironment(this);
        String command = getIntent().getStringExtra(EXTRA_COMMAND);
        String key = getIntent().getStringExtra(EXTRA_KEY);
        String dir = getIntent().getStringExtra(EXTRA_DIR);
        String projectName = null;
        if (command == null) {
            String linuxDir = ProotEnvironment.PROJECTS_IN_LINUX;
            if (dir != null) {
                File f = new File(dir);
                try {
                    linuxDir = linux.toLinuxPath(f);
                    projectName = f.getName();
                } catch (IllegalArgumentException ignored) {
                    // fora da pasta de projetos: começa na pasta padrão
                }
            }
            command = ProotEnvironment.interactiveShell(linuxDir);
            if (key == null) {
                key = "shell:" + linuxDir;
            }
        } else if (key == null) {
            key = "cmd:" + command;
        }
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (title == null) {
            title = projectName != null ? getString(R.string.term_title_project, projectName)
                    : getString(R.string.term_title);
        }

        TerminalSessions sessions = TerminalSessions.get();
        TerminalSessions.Entry entry = sessions.find(key);
        if (entry == null) {
            try {
                entry = sessions.create(this, key, title, command);
            } catch (IOException e) {
                Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
                finish();
                return;
            }
        }

        fontSp = getSharedPreferences(PREFS, MODE_PRIVATE).getInt("font_sp", 12);
        view.setTerminalViewClient(new Client());
        view.setTextSize(px(fontSp));
        view.setTypeface(Typeface.MONOSPACE);
        applyColors();
        sessions.attach(view, this);
        show(entry);
        view.requestFocus();

        findViewById(R.id.term_restart).setOnClickListener(v -> restart());
        findViewById(R.id.term_close).setOnClickListener(v -> finish());
    }

    @Override
    protected void onDestroy() {
        TerminalSessions.get().detach(view);
        if (isFinishing() && current != null && !current.finished) {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            if (!prefs.getBoolean("warned", false)) {
                prefs.edit().putBoolean("warned", true).apply();
                Toast.makeText(getApplicationContext(), R.string.term_still_running,
                        Toast.LENGTH_LONG).show();
            }
        }
        super.onDestroy();
    }

    private int px(int sp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp,
                getResources().getDisplayMetrics()));
    }

    /** Liga a sessão à tela e atualiza título e barra de "encerrada". */
    private void show(TerminalSessions.Entry entry) {
        current = entry;
        setTitle(entry.title);
        view.attachSession(entry.session);
        applyColors();
        updateFinished();
    }

    private void updateFinished() {
        boolean done = current != null && current.finished;
        finishedBar.setVisibility(done ? View.VISIBLE : View.GONE);
        if (done) {
            finishedText.setText(getString(R.string.term_finished, current.session.getExitStatus()));
        }
    }

    /** Cores do tema no esquema global do Termux (vale para todas as sessões). */
    private void applyColors() {
        int[] c = Themes.terminalColors(this);
        int[] scheme = TerminalColors.COLOR_SCHEME.mDefaultColors;
        scheme[TextStyle.COLOR_INDEX_FOREGROUND] = c[0];
        scheme[TextStyle.COLOR_INDEX_BACKGROUND] = c[1];
        scheme[TextStyle.COLOR_INDEX_CURSOR] = c[2];
        TerminalSession s = view.getCurrentSession();
        TerminalEmulator emu = s == null ? null : s.getEmulator();
        if (emu != null) {
            emu.mColors.reset();
            view.invalidate();
        }
    }

    private void restart() {
        if (current == null) {
            return;
        }
        TerminalSessions sessions = TerminalSessions.get();
        String key = current.key;
        String title = current.title;
        String command = current.command;
        sessions.close(current);
        try {
            show(sessions.create(this, key, title, command));
        } catch (IOException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    // ------------------------------------------------ TerminalSessions.Listener

    @Override
    public void onFinished(TerminalSessions.Entry e) {
        if (e == current) {
            updateFinished();
        }
    }

    @Override
    public void onTitle(TerminalSessions.Entry e) {
        // O título do programa não substitui o da tela.
    }

    // ------------------------------------------------------------------ menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.terminal, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        TerminalSession session = current == null ? null : current.session;
        if (id == R.id.term_paste) {
            if (session != null && !current.finished) {
                TerminalSessions.get().onPasteTextFromClipboard(session);
            }
        } else if (id == R.id.term_copy_all) {
            String text = transcript();
            if (text != null) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("terminal", text));
                Toast.makeText(this, R.string.term_copied, Toast.LENGTH_SHORT).show();
            }
        } else if (id == R.id.term_open_link) {
            openLink();
        } else if (id == R.id.term_tools) {
            if (session != null && !current.finished) {
                session.write("apk add vim nano htop bash less\r");
            }
        } else if (id == R.id.term_sessions) {
            chooseSession();
        } else if (id == R.id.term_end) {
            confirmEnd();
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    private String transcript() {
        TerminalSession s = current == null ? null : current.session;
        TerminalEmulator emu = s == null ? null : s.getEmulator();
        return emu == null ? null : emu.getScreen().getTranscriptTextWithFullLinesJoined();
    }

    private void openLink() {
        List<String> found = TerminalLinks.find(transcript());
        if (found.isEmpty()) {
            Toast.makeText(this, R.string.term_no_links, Toast.LENGTH_SHORT).show();
            return;
        }
        if (found.size() == 1) {
            openUrl(found.get(0));
            return;
        }
        // Os 10 mais recentes primeiro.
        List<String> last = new ArrayList<>();
        for (int i = found.size() - 1; i >= 0 && last.size() < 10; i--) {
            last.add(found.get(i));
        }
        new AlertDialog.Builder(this)
                .setItems(last.toArray(new String[0]), (d, which) -> openUrl(last.get(which)))
                .show();
    }

    /** Link sob o toque (junta linhas quebradas por estarem cheias), ou null. */
    private String linkAt(MotionEvent e) {
        TerminalSession s = current == null ? null : current.session;
        TerminalEmulator emu = s == null ? null : s.getEmulator();
        if (emu == null) {
            return null;
        }
        com.termux.terminal.TerminalBuffer buf = emu.getScreen();
        int[] cr = view.getColumnAndRow(e, false);
        int cols = emu.mColumns;
        int tapped = cr[1];
        int min = -buf.getActiveTranscriptRows();
        int max = emu.mRows - 1;
        if (tapped < min || tapped > max) {
            return null;
        }
        int first = tapped;
        while (first > min && tapped - first < 20 && buf.getLineWrap(first - 1)) {
            first--;
        }
        int last = tapped;
        while (last < max && last - tapped < 20 && buf.getLineWrap(last)) {
            last++;
        }
        String[] rows = new String[last - first + 1];
        boolean[] wrap = new boolean[rows.length];
        for (int r = first; r <= last; r++) {
            StringBuilder sb = new StringBuilder(cols);
            for (int c = 0; c < cols; c++) {
                String cell = buf.getSelectedText(c, r, c, r, false, false);
                sb.append(cell == null || cell.isEmpty() ? ' ' : cell.charAt(0));
            }
            rows[r - first] = sb.toString();
            wrap[r - first] = r < last;
        }
        return TerminalLinks.urlAtCell(rows, wrap, tapped - first, cr[0]);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show();
        }
    }

    private void chooseSession() {
        List<TerminalSessions.Entry> all = TerminalSessions.get().all();
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = all.get(i).title + (all.get(i).finished ? " (" + getString(R.string.term_restart) + ")" : "");
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.term_sessions)
                .setItems(names, (d, which) -> show(all.get(which)))
                .show();
    }

    private void confirmEnd() {
        if (current == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(R.string.term_end_confirm)
                .setPositiveButton(R.string.term_end, (d, w) -> {
                    TerminalSessions.get().close(current);
                    current = null;
                    finish();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ---------------------------------------------------------------- cliente

    private final class Client implements TerminalViewClient {

        @Override
        public float onScale(float scale) {
            if (scale < 0.9f || scale > 1.1f) {
                fontSp = Math.max(MIN_SP, Math.min(MAX_SP, fontSp + (scale > 1f ? 1 : -1)));
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt("font_sp", fontSp).apply();
                view.setTextSize(px(fontSp));
                return 1f;
            }
            return scale;
        }

        @Override
        public void onSingleTapUp(MotionEvent e) {
            String url = linkAt(e);
            if (url != null) {
                openUrl(url);
                return;
            }
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(view, 0);
            }
        }

        @Override
        public boolean shouldBackButtonBeMappedToEscape() {
            return false;
        }

        @Override
        public boolean shouldEnforceCharBasedInput() {
            return true;
        }

        @Override
        public boolean shouldUseCtrlSpaceWorkaround() {
            return false;
        }

        @Override
        public boolean isTerminalViewSelected() {
            return true;
        }

        @Override
        public void copyModeChanged(boolean copyMode) {
        }

        @Override
        public boolean onKeyDown(int keyCode, KeyEvent e, TerminalSession session) {
            extraKeys.post(extraKeys::clearOnce);
            return false;
        }

        @Override
        public boolean onKeyUp(int keyCode, KeyEvent e) {
            extraKeys.post(extraKeys::clearOnce);
            return false;
        }

        @Override
        public boolean onLongPress(MotionEvent event) {
            return false; // a TerminalView abre a seleção com Copiar/Colar
        }

        @Override
        public boolean readControlKey() {
            return extraKeys.isCtrl();
        }

        @Override
        public boolean readAltKey() {
            return extraKeys.isAlt();
        }

        @Override
        public boolean readShiftKey() {
            return false;
        }

        @Override
        public boolean readFnKey() {
            return false;
        }

        @Override
        public boolean onCodePoint(int codePoint, boolean ctrlDown, TerminalSession session) {
            extraKeys.post(extraKeys::clearOnce);
            return false;
        }

        @Override
        public void onEmulatorSet() {
            applyColors();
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
}
