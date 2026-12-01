package com.example.linha.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.HorizontalScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.linha.R;
import com.example.linha.databinding.ActivityDatabaseBinding;
import com.example.linha.linux.LinuxProcess;
import com.example.linha.linux.ProotEnvironment;
import com.example.linha.project.Database;
import com.example.linha.project.Drivers;
import com.example.linha.project.Projects;
import com.example.linha.project.Syntax;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.rosemoe.sora.lang.EmptyLanguage;

/**
 * Banco de dados: liga o MariaDB local, abre arquivos SQLite do projeto e roda
 * comandos SQL com o resultado em grade.
 */
public class DatabaseActivity extends BaseActivity {

    /** Caminho do projeto (opcional). Com projeto, aparecem os arquivos SQLite e os drivers. */
    public static final String EXTRA_PROJECT = "project";

    private static final int MAX_CELL = 200;

    private interface ResultsCallback {
        void onResults(List<Database.Result> results);
    }

    private ActivityDatabaseBinding binding;
    private ProotEnvironment linux;
    private File project;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final DatabaseServer server = DatabaseServer.get();
    private SharedPreferences prefs;

    /** Fontes: índice 0 é o MariaDB; depois os arquivos SQLite. */
    private final List<File> sqliteFiles = new ArrayList<>();
    private int sourceIndex;
    private boolean ignoreSourceEvents;
    private final List<String> databases = new ArrayList<>();
    private boolean ignoreDatabaseEvents;
    private LinuxProcess queryProcess;
    private boolean busy;

    private final DatabaseServer.Listener serverListener = new DatabaseServer.Listener() {
        @Override
        public void onReady() {
            runOnUiThread(() -> {
                updateServerUi();
                if (isMariaDb()) {
                    refreshDatabases();
                }
            });
        }

        @Override
        public void onFailed(String tail) {
            runOnUiThread(() -> {
                updateServerUi();
                Toast.makeText(DatabaseActivity.this, R.string.db_failed, Toast.LENGTH_LONG).show();
            });
        }

        @Override
        public void onStopped() {
            runOnUiThread(() -> {
                updateServerUi();
                databases.clear();
                setDatabaseSpinner();
                showTables(new ArrayList<>());
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDatabaseBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setTitle(R.string.db_title);
        linux = new ProotEnvironment(this);
        prefs = getSharedPreferences("db", MODE_PRIVATE);

        String path = getIntent().getStringExtra(EXTRA_PROJECT);
        project = path != null ? new File(path) : null;

        setUpEditor();
        binding.dbToggle.setOnClickListener(v -> toggleServer());
        binding.dbConnect.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.db_connect)
                .setMessage(R.string.db_connect_help)
                .setPositiveButton(R.string.ok, null)
                .show());
        binding.dbLog.setOnClickListener(v -> showLog());
        binding.dbRun.setOnClickListener(v -> {
            if (busy) {
                stopQuery();
            } else {
                runUserQuery();
            }
        });
        binding.dbHistory.setOnClickListener(v -> showHistory());
        binding.dbClear.setOnClickListener(v -> {
            binding.dbEditor.setText("");
            binding.dbResults.removeAllViews();
        });
        if (project != null) {
            binding.dbAddDriver.setVisibility(View.VISIBLE);
            binding.dbAddDriver.setOnClickListener(v -> chooseDriver());
        }

        loadSources();
        binding.dbSource.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (ignoreSourceEvents) {
                    return;
                }
                if (project != null && position == sqliteFiles.size() + 1) {
                    // "Novo arquivo SQLite…"
                    selectSource(sourceIndex);
                    Dialogs.askText(DatabaseActivity.this, R.string.db_source_new_sqlite,
                            R.string.db_new_sqlite_hint, null, DatabaseActivity.this::createSqlite);
                    return;
                }
                sourceIndex = position;
                onSourceChanged();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        binding.dbDatabase.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!ignoreDatabaseEvents) {
                    refreshTables();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        onSourceChanged();
    }

    @Override
    protected void onResume() {
        super.onResume();
        server.setListener(serverListener);
        updateServerUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        server.setListener(null);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (queryProcess != null) {
            queryProcess.kill();
        }
        binding.dbEditor.release();
        executor.shutdown();
    }

    // ------------------------------------------------------------ editor

    private void setUpEditor() {
        binding.dbEditor.setColorScheme(PocketScheme.create(this));
        binding.dbEditor.setTypefaceText(Typeface.MONOSPACE);
        binding.dbEditor.setTextSize(14);
        Syntax syntax = Syntax.forFileName("consulta.sql");
        binding.dbEditor.setEditorLanguage(syntax != null ? new SyntaxLanguage(syntax) : new EmptyLanguage());
    }

    // ------------------------------------------------------------ servidor

    private void updateServerUi() {
        switch (server.state()) {
            case RUNNING:
                binding.dbStatus.setText(R.string.db_running);
                binding.dbToggle.setText(R.string.db_stop);
                break;
            case STARTING:
                binding.dbStatus.setText(R.string.db_starting);
                binding.dbToggle.setText(R.string.db_stop);
                break;
            default:
                binding.dbStatus.setText(R.string.db_stopped);
                binding.dbToggle.setText(R.string.db_start);
                break;
        }
    }

    private void toggleServer() {
        if (server.state() == DatabaseServer.State.STOPPED) {
            server.start(this, serverListener);
        } else {
            server.stop(this);
        }
        updateServerUi();
    }

    private void showLog() {
        String text = server.log().trim();
        TextView view = new TextView(this);
        view.setText(text.isEmpty() ? "-" : text);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextSize(12);
        view.setTextColor(Themes.color(this, R.attr.pdText));
        view.setTextIsSelectable(true);
        int pad = dp(16);
        view.setPadding(pad, pad, pad, pad);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(view);
        new AlertDialog.Builder(this)
                .setTitle(R.string.db_log)
                .setView(scroll)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    // ------------------------------------------------------------ fontes

    private boolean isMariaDb() {
        return sourceIndex == 0;
    }

    private File currentSqlite() {
        return sourceIndex >= 1 && sourceIndex <= sqliteFiles.size() ? sqliteFiles.get(sourceIndex - 1) : null;
    }

    private void loadSources() {
        sqliteFiles.clear();
        if (project != null) {
            List<File> all = new ArrayList<>();
            Projects.listFiles(project, all);
            for (File f : all) {
                String n = f.getName().toLowerCase(Locale.ROOT);
                if (n.endsWith(".db") || n.endsWith(".sqlite") || n.endsWith(".sqlite3")) {
                    sqliteFiles.add(f);
                }
            }
        }
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.db_source_mariadb));
        for (File f : sqliteFiles) {
            labels.add(project != null ? relative(f) : f.getName());
        }
        if (project != null) {
            labels.add(getString(R.string.db_source_new_sqlite));
        }
        ignoreSourceEvents = true;
        binding.dbSource.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        if (sourceIndex > sqliteFiles.size()) {
            sourceIndex = 0;
        }
        binding.dbSource.setSelection(sourceIndex);
        binding.dbSource.post(() -> ignoreSourceEvents = false);
    }

    private String relative(File f) {
        String base = project.getAbsolutePath() + File.separator;
        String p = f.getAbsolutePath();
        return p.startsWith(base) ? p.substring(base.length()) : f.getName();
    }

    private void selectSource(int index) {
        ignoreSourceEvents = true;
        binding.dbSource.setSelection(index);
        binding.dbSource.post(() -> ignoreSourceEvents = false);
    }

    private void createSqlite(String name) {
        String n = name.trim();
        if (!n.toLowerCase(Locale.ROOT).endsWith(".db") || n.contains("/") || n.startsWith(".")) {
            Toast.makeText(this, R.string.db_new_sqlite_hint, Toast.LENGTH_SHORT).show();
            return;
        }
        File f = new File(project, n);
        try {
            if (!f.exists() && !f.createNewFile()) {
                throw new IOException(n);
            }
        } catch (IOException e) {
            Dialogs.error(this, e);
            return;
        }
        loadSources();
        for (int i = 0; i < sqliteFiles.size(); i++) {
            if (sqliteFiles.get(i).equals(f)) {
                sourceIndex = i + 1;
            }
        }
        selectSource(sourceIndex);
        onSourceChanged();
    }

    private void onSourceChanged() {
        boolean maria = isMariaDb();
        binding.dbDatabase.setVisibility(maria ? View.VISIBLE : View.GONE);
        showTables(new ArrayList<>());
        if (maria) {
            databases.clear();
            setDatabaseSpinner();
            if (server.isRunning()) {
                refreshDatabases();
            }
        } else {
            refreshTables();
        }
    }

    // ------------------------------------------------------------ bancos e tabelas

    private void setDatabaseSpinner() {
        ignoreDatabaseEvents = true;
        binding.dbDatabase.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, new ArrayList<>(databases)));
        int sel = databases.indexOf(Database.DEFAULT_DB);
        if (sel >= 0) {
            binding.dbDatabase.setSelection(sel);
        }
        binding.dbDatabase.post(() -> ignoreDatabaseEvents = false);
    }

    private void refreshDatabases() {
        runSql("SHOW DATABASES", false, results -> {
            databases.clear();
            if (!results.isEmpty()) {
                for (List<String> row : results.get(0).rows) {
                    databases.add(row.get(0));
                }
            }
            setDatabaseSpinner();
            refreshTables();
        });
    }

    private String selectedDatabase() {
        Object item = binding.dbDatabase.getSelectedItem();
        return item != null ? item.toString() : null;
    }

    private void refreshTables() {
        String sql = isMariaDb() ? "SHOW TABLES"
                : "SELECT name FROM sqlite_master WHERE type='table' ORDER BY name";
        if (isMariaDb() && (!server.isRunning() || selectedDatabase() == null)) {
            showTables(new ArrayList<>());
            return;
        }
        runSql(sql, false, results -> {
            List<String> names = new ArrayList<>();
            if (!results.isEmpty()) {
                for (List<String> row : results.get(0).rows) {
                    names.add(row.get(0));
                }
            }
            showTables(names);
        });
    }

    private void showTables(List<String> names) {
        binding.dbTables.removeAllViews();
        for (String name : names) {
            TextView chip = new TextView(this);
            chip.setText(name);
            chip.setTextColor(Themes.color(this, R.attr.pdText));
            chip.setTextSize(13);
            chip.setBackgroundResource(R.drawable.bg_tree_selected);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(4), dp(6), dp(4));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                binding.dbEditor.setText("SELECT * FROM " + Database.quoteIdent(name) + " LIMIT 100;");
                runUserQuery();
            });
            binding.dbTables.addView(chip);
        }
    }

    // ------------------------------------------------------------ executar

    /**
     * Roda o SQL no Linux e devolve os resultados na thread da tela. Só um
     * comando por vez. Devolve false se não começou.
     */
    private boolean runSql(String sql, boolean visible, ResultsCallback callback) {
        if (busy) {
            return false;
        }
        boolean maria = isMariaDb();
        File sqlite = currentSqlite();
        if (maria && !server.isRunning()) {
            if (visible) {
                Toast.makeText(this, R.string.db_start_first, Toast.LENGTH_SHORT).show();
            }
            return false;
        }
        if (!maria && sqlite == null) {
            return false;
        }
        String script = maria ? Database.mariaDbScript(sql) : Database.sqliteScript(sql);
        String command = maria
                ? Database.installCommand() + Database.mariaDbCommand(selectedDatabase())
                : Database.installCommand() + Database.sqliteCommand(linux.toLinuxPath(sqlite));
        setBusy(visible);
        executor.execute(() -> {
            StringBuilder out = new StringBuilder();
            try {
                File file = new File(linux.getRootfs(), "tmp/compilei/consulta.sql");
                File dir = file.getParentFile();
                if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
                    throw new IOException("Não consegui criar " + dir);
                }
                Files.write(file.toPath(), script.getBytes(StandardCharsets.UTF_8));
                LinuxProcess p = linux.start(command, new LinuxProcess.Listener() {
                    @Override
                    public void onOutput(String text) {
                        synchronized (out) {
                            out.append(text);
                        }
                    }

                    @Override
                    public void onExit(int exitCode) {
                        String text;
                        synchronized (out) {
                            text = out.toString();
                        }
                        runOnUiThread(() -> finishQuery(text, maria, callback));
                    }
                });
                runOnUiThread(() -> queryProcess = p);
            } catch (IOException e) {
                runOnUiThread(() -> {
                    clearBusy();
                    if (!isDestroyed()) {
                        Dialogs.error(this, e);
                    }
                });
            }
        });
        return true;
    }

    private void finishQuery(String text, boolean maria, ResultsCallback callback) {
        clearBusy();
        if (isDestroyed()) {
            return;
        }
        List<Database.Result> results = Database.parse(text, maria);
        if (results.isEmpty() && !text.trim().isEmpty()) {
            // Saída sem separador: erro do próprio cliente (ex.: servidor fora do ar).
            Database.Result r = new Database.Result();
            r.error = text.trim();
            results.add(r);
        }
        callback.onResults(results);
    }

    private void setBusy(boolean visible) {
        busy = true;
        if (visible) {
            binding.dbRun.setText(R.string.db_stop_query);
        } else {
            binding.dbRun.setEnabled(false);
        }
    }

    private void clearBusy() {
        busy = false;
        queryProcess = null;
        binding.dbRun.setEnabled(true);
        binding.dbRun.setText(R.string.db_run);
    }

    private void stopQuery() {
        if (queryProcess != null) {
            queryProcess.kill();
        }
    }

    private void runUserQuery() {
        String sql = binding.dbEditor.getText().toString().trim();
        if (sql.isEmpty()) {
            return;
        }
        boolean started = runSql(sql, true, results -> {
            showResults(results);
            refreshTables();
        });
        if (started) {
            addHistory(sql);
        }
    }

    // ------------------------------------------------------------ histórico

    private List<String> history() {
        return Database.decodeHistory(prefs.getString("history", ""));
    }

    private void addHistory(String sql) {
        List<String> list = history();
        list.remove(sql);
        list.add(0, sql);
        prefs.edit().putString("history", Database.encodeHistory(list)).apply();
    }

    private void showHistory() {
        List<String> list = history();
        if (list.isEmpty()) {
            return;
        }
        String[] labels = new String[list.size()];
        for (int i = 0; i < labels.length; i++) {
            String one = list.get(i).replaceAll("\\s+", " ");
            labels[i] = one.length() > 100 ? one.substring(0, 100) + "…" : one;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.db_history)
                .setItems(labels, (d, which) -> binding.dbEditor.setText(list.get(which)))
                .show();
    }

    // ------------------------------------------------------------ resultados

    private void showResults(List<Database.Result> results) {
        binding.dbResults.removeAllViews();
        for (Database.Result r : results) {
            TextView title = new TextView(this);
            title.setTextSize(14);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setPadding(0, dp(8), 0, dp(4));
            if (r.error != null) {
                title.setText(r.error);
                title.setTextColor(Themes.color(this, R.attr.pdError));
                title.setTextIsSelectable(true);
            } else if (!r.columns.isEmpty() && !r.rows.isEmpty()) {
                title.setText(getResources().getQuantityString(R.plurals.db_rows, r.rows.size(), r.rows.size()));
                title.setTextColor(Themes.color(this, R.attr.pdAccentLight));
            } else if (r.affected >= 0) {
                title.setText(getString(R.string.db_affected, r.affected));
                title.setTextColor(Themes.color(this, R.attr.pdOk));
            } else {
                title.setText(R.string.db_no_rows);
                title.setTextColor(Themes.color(this, R.attr.pdMuted));
            }
            binding.dbResults.addView(title);
            if (r.error == null && !r.columns.isEmpty()) {
                binding.dbResults.addView(buildTable(r));
            }
            if (r.truncated) {
                TextView warn = new TextView(this);
                warn.setText(R.string.db_truncated);
                warn.setTextColor(Themes.color(this, R.attr.pdMuted));
                warn.setTextSize(12);
                binding.dbResults.addView(warn);
            }
        }
    }

    private HorizontalScrollView buildTable(Database.Result r) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        TableLayout table = new TableLayout(this);
        table.addView(buildRow(r.columns, true));
        for (List<String> row : r.rows) {
            table.addView(buildRow(row, false));
        }
        scroll.addView(table);
        return scroll;
    }

    private TableRow buildRow(List<String> values, boolean header) {
        TableRow row = new TableRow(this);
        int border = Themes.color(this, R.attr.pdBorder);
        int fill = header ? Themes.color(this, R.attr.pdSurface2) : 0;
        for (String value : values) {
            TextView cell = new TextView(this);
            String text = value.length() > MAX_CELL ? value.substring(0, MAX_CELL) + "…" : value;
            cell.setText(text);
            cell.setTypeface(Typeface.MONOSPACE, header ? Typeface.BOLD : Typeface.NORMAL);
            cell.setTextSize(12);
            cell.setTextColor(Themes.color(this, R.attr.pdText));
            cell.setGravity(Gravity.START);
            cell.setPadding(dp(6), dp(6), dp(6), dp(6));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(fill);
            bg.setStroke(1, border);
            cell.setBackground(bg);
            row.addView(cell);
        }
        return row;
    }

    // ------------------------------------------------------------ drivers

    private void chooseDriver() {
        String[] labels = {getString(R.string.db_driver_mariadb), getString(R.string.db_driver_sqlite)};
        Drivers.Driver[] drivers = {Drivers.Driver.MARIADB, Drivers.Driver.SQLITE};
        new AlertDialog.Builder(this)
                .setTitle(R.string.db_add_driver)
                .setItems(labels, (d, which) -> addDriver(drivers[which]))
                .show();
    }

    private void addDriver(Drivers.Driver driver) {
        Context app = getApplicationContext();
        Toast.makeText(this, R.string.db_downloading, Toast.LENGTH_SHORT).show();
        Thread t = new Thread(() -> {
            String message;
            try {
                File jar = Drivers.download(project, driver);
                message = app.getString(R.string.db_driver_added, jar.getName());
            } catch (IOException e) {
                message = e.getMessage() != null ? e.getMessage() : e.toString();
            }
            String finalMessage = message;
            runOnUiThread(() -> Toast.makeText(app, finalMessage, Toast.LENGTH_LONG).show());
        }, "db-driver");
        t.setDaemon(true);
        t.start();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
