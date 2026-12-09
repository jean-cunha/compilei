package com.example.linha.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.example.linha.R;
import com.example.linha.Settings;
import com.example.linha.databinding.ActivityEditorBinding;
import com.example.linha.databinding.PartConsoleBinding;
import com.example.linha.databinding.PartEditorAreaBinding;
import com.example.linha.databinding.PartFilesPanelBinding;
import com.example.linha.linux.LinuxProcess;
import com.example.linha.linux.ProotEnvironment;
import com.example.linha.project.Gui;
import com.example.linha.project.Importer;
import com.example.linha.project.Language;
import com.example.linha.project.OpenTabs;
import com.example.linha.project.ProjectTree;
import com.example.linha.project.Projects;
import com.example.linha.project.Runner;
import com.example.linha.project.Syntax;
import com.example.linha.vnc.ScreenWatch;
import com.example.linha.vnc.VncClient;
import com.google.android.material.tabs.TabLayout;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.PublishSearchResultEvent;
import io.github.rosemoe.sora.event.SelectionChangeEvent;
import io.github.rosemoe.sora.langs.java.JavaLanguage;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.EditorSearcher;

/**
 * Editor de um projeto: abas, explorador de arquivos, busca, console, a
 * tela virtual e a página Web. No celular em pé, os painéis e a navegação
 * ficam embaixo; em tela larga (deitado ou tablet), ficam na lateral.
 */
public class EditorActivity extends BaseActivity {

    public static final String EXTRA_PROJECT = "project";

    private static final int MAX_CONSOLE_CHARS = 200_000;
    private static final int MAX_TREE_ENTRIES = 2000;
    private static final int WEB_MAX_RETRIES = 30;

    /** Menor tela virtual: cabe uma janela Swing de 1024x768. */
    private static final int MIN_SCREEN_W = 1024;
    private static final int MIN_SCREEN_H = 768;

    /** A partir desta largura (dp), navegação e explorador vão para a lateral. */
    private static final int WIDE_DP = 600;

    /** Teclas que faltam ou ficam escondidas no teclado do celular. */
    private static final String[] SYMBOLS = {
            "⇥", "{", "}", "(", ")", ";", "\"", "=", ".", ",", "[", "]",
            "<", ">", "+", "-", "*", "/", "!", "&", "|", "'", ":", "%", "#", "$"};
    private static final String[] SYMBOL_INSERTS = {
            "    ", "{", "}", "(", ")", ";", "\"", "=", ".", ",", "[", "]",
            "<", ">", "+", "-", "*", "/", "!", "&", "|", "'", ":", "%", "#", "$"};

    /** Um arquivo aberto numa aba. */
    private static final class OpenFile {
        File file;
        String text;
        boolean dirty;

        OpenFile(File file, String text) {
            this.file = file;
            this.text = text;
        }
    }

    private ActivityEditorBinding binding;
    private PartEditorAreaBinding area;
    private PartFilesPanelBinding files;
    private PartConsoleBinding consoleUi;
    private CodeEditor editor;
    private LinearLayout column;

    private ProotEnvironment linux;
    private File project;

    private final List<OpenFile> openFiles = new ArrayList<>();
    private int current = -1;
    /** Evita marcar o arquivo como alterado quando o próprio app troca o texto. */
    private boolean loadingText;

    private final List<ProjectTree.Node> tree = new ArrayList<>();
    /** Pasta escolhida na árvore: é onde os arquivos novos são criados. */
    private File selectedDir;
    /** Suspende o gravar de abas enquanto elas voltam do disco. */
    private boolean restoringTabs;
    /** Pastas recolhidas no explorador (as outras aparecem abertas). */
    private final Set<String> collapsed = new HashSet<>();
    private TreeAdapter treeAdapter;

    // Estado dos painéis
    private boolean wide;
    private boolean filesOpen;
    private boolean consoleOpen;
    private boolean searchOpen;
    private boolean imeVisible;

    private LinuxProcess process;
    /** Linguagem do programa em execução (ou da última execução). */
    private Language runningLanguage;
    /** Muda a cada Executar; evita que uma espera de tela antiga inicie o programa. */
    private int runToken;
    private VncClient vnc;
    /** Do toque em Executar até o programa terminar (inclui a espera pela tela). */
    private boolean running;
    /** Já rodou algum programa com janela nesta tela? (mostra "Tela do programa" no menu) */
    private boolean hasScreen;
    /** Já mostrou uma página nesta tela? (o atalho "Página" fica na barra de status) */
    private boolean hasWeb;
    /** A prévia desta execução foi aberta sozinha, pela porta que o servidor avisou. */
    private boolean webFromOutput;
    private int webRetries;
    private String webUrl;
    /** Decide quando a tela do programa volta sozinha; criado em startScreen. */
    private ScreenWatch screenWatch;
    /** Último estado dos atalhos da barra de status (evita redesenhar à toa). */
    private int chipState = -1;
    private final StringBuilder console = new StringBuilder();
    /** Agrupador da saída da execução atual (a tela atualiza no máximo a cada 50 ms). */
    private OutputBatcher outBatcher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEditorBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        area = binding.area;
        files = binding.files;
        consoleUi = binding.console;
        editor = area.editor;

        linux = new ProotEnvironment(this);
        project = new File(getIntent().getStringExtra(EXTRA_PROJECT));
        binding.top.projectName.setText(project.getName());

        setUpTopBar();
        setUpEditor();
        setUpTabs();
        setUpFileTree();
        setUpSearch();
        setUpConsole();
        setUpScreen();
        setUpWeb();
        setUpKeyboardWatcher();

        wide = getResources().getConfiguration().screenWidthDp >= WIDE_DP;
        // Em tela larga o explorador já começa aberto, como no computador.
        filesOpen = wide;
        applyLayout();

        // Primeiro as abas da última vez; sem nenhuma, o arquivo principal
        // (ou o primeiro de texto) ao entrar no projeto.
        restoreTabs();
        if (openFiles.isEmpty()) {
            File first = null;
            try {
                Runner.Target main = Runner.find(project, null);
                if (main != null) {
                    first = main.entry;
                }
            } catch (IOException ignored) {
                // cai para o primeiro arquivo da árvore
            }
            if (first == null) {
                for (ProjectTree.Node e : tree) {
                    try {
                        if (!e.dir && Projects.isEditableText(e.file)) {
                            first = e.file;
                            break;
                        }
                    } catch (IOException ignored) {
                        // pula arquivos ilegíveis
                    }
                }
            }
            if (first != null) {
                openFile(first);
            }
        }
        if (openFiles.isEmpty()) {
            filesOpen = true;
            updatePanels();
        }
        updateEmptyState();
        updateRunButton();
        setStatusOk();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySettingsOnResume();
        reloadChangedFiles();
        refreshTree();
    }

    /**
     * Depois de voltar do Claude Code ou do terminal, relê do disco os arquivos
     * abertos que mudaram (desde que não tenham alterações não salvas).
     */
    private void reloadChangedFiles() {
        for (int i = openFiles.size() - 1; i >= 0; i--) {
            OpenFile f = openFiles.get(i);
            if (f.dirty) {
                continue;
            }
            if (!f.file.exists()) {
                // O arquivo foi apagado por fora (terminal, Claude): fecha a aba.
                closeTab(i);
                continue;
            }
            try {
                String onDisk = Projects.readText(f.file);
                if (!onDisk.equals(f.text)) {
                    f.text = onDisk;
                    if (i == current) {
                        loadingText = true;
                        editor.setText(onDisk);
                        loadingText = false;
                    }
                }
            } catch (IOException ignored) {
                // mantém o texto que já está na aba
            }
        }
    }

    @Override
    protected boolean usesOwnTopBar() {
        return true;
    }

    @Override
    protected boolean canRecreateForTheme() {
        return !running;
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveAll(false);
        saveTabs();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (outBatcher != null) {
            outBatcher.discard();
        }
        if (process != null && process.isAlive()) {
            process.kill();
        }
        stopScreen();
        area.webView.destroy();
        editor.release();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean nowWide = newConfig.screenWidthDp >= WIDE_DP;
        if (nowWide != wide) {
            wide = nowWide;
            applyLayout();
        } else if (wide) {
            buildNav();
        }
    }

    @Override
    public void onBackPressed() {
        if (searchOpen) {
            closeSearch();
        } else if (area.webPanel.getVisibility() == View.VISIBLE && area.webView.canGoBack()) {
            area.webView.goBack();
        } else if (!wide && (filesOpen || consoleOpen)) {
            filesOpen = false;
            consoleOpen = false;
            updatePanels();
        } else {
            super.onBackPressed();
        }
    }

    // ------------------------------------------------------------ arranjo

    /**
     * Monta a tela para o celular em pé (tudo embaixo) ou para tela larga
     * (navegação e explorador na lateral). Só move as views de lugar, então
     * girar a tela não perde o texto nem para o programa.
     */
    private void applyLayout() {
        boolean hadFocus = editor.hasFocus();
        LinearLayout body = binding.body;
        View[] parts = {area.getRoot(), binding.symbolsBar, binding.status.getRoot(),
                binding.sidePanel, binding.consolePanel, binding.nav};
        for (View v : parts) {
            ViewGroup parent = (ViewGroup) v.getParent();
            if (parent != null) {
                parent.removeView(v);
            }
        }
        body.removeAllViews();
        if (column != null) {
            column.removeAllViews();
        }
        int dp = Math.round(getResources().getDisplayMetrics().density);
        if (!wide) {
            body.setOrientation(LinearLayout.VERTICAL);
            body.addView(area.getRoot(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            body.addView(binding.symbolsBar, matchWidth(42 * dp));
            body.addView(binding.status.getRoot(), matchWidth(36 * dp));
            LinearLayout.LayoutParams side = matchWidth(330 * dp);
            side.setMargins(6 * dp, 6 * dp, 6 * dp, 0);
            binding.sidePanel.setBackgroundResource(R.drawable.bg_panel);
            body.addView(binding.sidePanel, side);
            LinearLayout.LayoutParams con = matchWidth(300 * dp);
            con.setMargins(6 * dp, 6 * dp, 6 * dp, 0);
            binding.consolePanel.setBackgroundResource(R.drawable.bg_panel);
            body.addView(binding.consolePanel, con);
            binding.nav.setOrientation(LinearLayout.HORIZONTAL);
            binding.nav.setPadding(0, 0, 0, 0);
            body.addView(binding.nav, matchWidth(68 * dp));
        } else {
            body.setOrientation(LinearLayout.HORIZONTAL);
            binding.nav.setOrientation(LinearLayout.VERTICAL);
            binding.nav.setPadding(6 * dp, 6 * dp, 6 * dp, 6 * dp);
            body.addView(binding.nav, new LinearLayout.LayoutParams(88 * dp,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout.LayoutParams side = new LinearLayout.LayoutParams(280 * dp,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            side.setMargins(0, 0, 2 * dp, 0);
            binding.sidePanel.setBackgroundColor(Themes.color(this, R.attr.pdSurface));
            body.addView(binding.sidePanel, side);
            if (column == null) {
                column = new LinearLayout(this);
                column.setOrientation(LinearLayout.VERTICAL);
            }
            body.addView(column, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            column.addView(area.getRoot(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            binding.consolePanel.setBackgroundColor(Themes.color(this, R.attr.pdSurface));
            column.addView(binding.consolePanel, matchWidth(220 * dp));
            column.addView(binding.symbolsBar, matchWidth(42 * dp));
            column.addView(binding.status.getRoot(), matchWidth(36 * dp));
        }
        buildNav();
        updatePanels();
        if (hadFocus) {
            editor.post(editor::requestFocus);
        }
    }

    private static LinearLayout.LayoutParams matchWidth(int height) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
    }

    private static final int NAV_FILES = 0;
    private static final int NAV_SEARCH = 1;
    private static final int NAV_GIT = 2;
    private static final int NAV_SETTINGS = 3;

    /** Itens da navegação: barra de baixo (em pé) ou lateral (tela larga). */
    private void buildNav() {
        LinearLayout nav = binding.nav;
        nav.removeAllViews();
        int[] icons = {R.drawable.ic_folder, R.drawable.ic_search, R.drawable.ic_git, R.drawable.ic_settings};
        int[] labels = {R.string.nav_files, R.string.nav_search, R.string.nav_git, R.string.nav_settings};
        int dp = Math.round(getResources().getDisplayMetrics().density);
        int itemDp = navItemDp(getResources().getConfiguration().screenHeightDp, icons.length);
        LayoutInflater inflater = getLayoutInflater();
        for (int i = 0; i < icons.length; i++) {
            View item = inflater.inflate(R.layout.item_nav, nav, false);
            ((ImageView) item.findViewById(R.id.nav_icon)).setImageResource(icons[i]);
            TextView label = item.findViewById(R.id.nav_label);
            label.setText(labels[i]);
            if (wide && itemDp < 56) {
                label.setVisibility(View.GONE);
            }
            LinearLayout.LayoutParams lp = wide
                    ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, itemDp * dp)
                    : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(4 * dp, 4 * dp, 4 * dp, 4 * dp);
            final int which = i;
            item.setOnClickListener(v -> onNav(which));
            nav.addView(item, lp);
        }
        updateNav();
    }

    /**
     * Altura (dp) de cada item da barra lateral: 76 dp se couber, menos se a
     * tela estiver deitada e baixa, mas nunca abaixo de 40 dp.
     */
    static int navItemDp(int screenHeightDp, int items) {
        int each = (screenHeightDp - 56 - 24 - 12) / items - 8;
        return Math.max(40, Math.min(76, each));
    }

    private void onNav(int which) {
        if (which == NAV_FILES) {
            filesOpen = !filesOpen;
            if (filesOpen) {
                if (!wide) {
                    consoleOpen = false;
                }
                refreshTree();
                hideKeyboard();
            }
            updatePanels();
        } else if (which == NAV_SEARCH) {
            if (searchOpen) {
                closeSearch();
            } else {
                openSearch();
            }
        } else if (which == NAV_GIT) {
            saveAll(false);
            Intent intent = new Intent(this, GitActivity.class);
            intent.putExtra(GitActivity.EXTRA_PROJECT, project.getAbsolutePath());
            startActivity(intent);
        } else if (which == NAV_SETTINGS) {
            showSettings();
        }
    }

    /** Destaca os itens da navegação cujo painel está aberto. */
    private void updateNav() {
        boolean[] selected = {filesOpen, searchOpen, false, false};
        int accent = Themes.color(this, R.attr.pdAccentLight);
        int text = Themes.color(this, R.attr.pdText);
        int muted = Themes.color(this, R.attr.pdMuted);
        for (int i = 0; i < binding.nav.getChildCount(); i++) {
            View item = binding.nav.getChildAt(i);
            boolean on = i < selected.length && selected[i];
            item.setBackgroundResource(on ? R.drawable.bg_nav_selected : 0);
            ((ImageView) item.findViewById(R.id.nav_icon))
                    .setImageTintList(android.content.res.ColorStateList.valueOf(on ? accent : muted));
            TextView label = item.findViewById(R.id.nav_label);
            label.setTextColor(on ? text : muted);
        }
    }

    /**
     * Mostra ou esconde painéis conforme o estado. No celular em pé, com o
     * teclado aberto, os painéis de baixo saem para sobrar espaço para o código.
     */
    private void updatePanels() {
        boolean editorFocused = editor.hasFocus();
        if (wide) {
            binding.sidePanel.setVisibility(filesOpen ? View.VISIBLE : View.GONE);
            binding.consolePanel.setVisibility(consoleOpen ? View.VISIBLE : View.GONE);
            binding.nav.setVisibility(View.VISIBLE);
        } else {
            binding.sidePanel.setVisibility(filesOpen && !imeVisible ? View.VISIBLE : View.GONE);
            binding.consolePanel.setVisibility(
                    consoleOpen && !(imeVisible && editorFocused) ? View.VISIBLE : View.GONE);
            binding.nav.setVisibility(imeVisible ? View.GONE : View.VISIBLE);
        }
        binding.symbolsBar.setVisibility(imeVisible && editorFocused ? View.VISIBLE : View.GONE);
        area.searchBar.setVisibility(searchOpen ? View.VISIBLE : View.GONE);
        files.filesToggle.setImageResource(R.drawable.ic_chevron_down);
        updateNav();
    }

    /** Acompanha o teclado do celular (abre e fecha) pela área visível da janela. */
    private void setUpKeyboardWatcher() {
        View root = binding.getRoot();
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            Rect visible = new Rect();
            root.getWindowVisibleDisplayFrame(visible);
            boolean shown = isKeyboardVisible(root.getRootView().getHeight(), visible.bottom);
            if (shown != imeVisible) {
                imeVisible = shown;
                updatePanels();
            }
        });
        editor.setOnFocusChangeListener((v, hasFocus) -> updatePanels());
    }

    /** O teclado está aberto quando ele tira mais de 15% da altura da janela. */
    static boolean isKeyboardVisible(int rootHeight, int visibleBottom) {
        return rootHeight > 0 && rootHeight - visibleBottom > rootHeight * 0.15f;
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(binding.getRoot().getWindowToken(), 0);
        }
    }

    // ---------------------------------------------------------- barra de cima

    private void setUpTopBar() {
        binding.top.projectSwitch.setOnClickListener(this::showProjects);
        binding.top.btnTerminal.setOnClickListener(v -> {
            saveAll(false);
            Intent intent = new Intent(this, TerminalActivity.class);
            intent.putExtra(TerminalActivity.EXTRA_DIR, project.getAbsolutePath());
            startActivity(intent);
        });
        binding.top.btnAi.setOnClickListener(v -> openAssistants());
        binding.top.btnMore.setOnClickListener(this::showMenu);
    }

    private void openAssistants() {
        saveAll(false);
        Intent intent = new Intent(this, AssistantsActivity.class);
        intent.putExtra(AssistantsActivity.EXTRA_PROJECT, project.getAbsolutePath());
        startActivity(intent);
    }

    private void openDatabase() {
        saveAll(false);
        Intent intent = new Intent(this, DatabaseActivity.class);
        intent.putExtra(DatabaseActivity.EXTRA_PROJECT, project.getAbsolutePath());
        startActivity(intent);
    }

    /** Toque no nome do projeto: troca para outro projeto. */
    private void showProjects(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        List<File> all = Projects.list(project.getParentFile());
        for (int i = 0; i < all.size(); i++) {
            popup.getMenu().add(Menu.NONE, i, i, all.get(i).getName());
        }
        popup.getMenu().add(Menu.NONE, -1, all.size(), R.string.action_projects);
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == -1) {
                finish();
                return true;
            }
            File other = all.get(item.getItemId());
            if (other.equals(project)) {
                return true;
            }
            if (running) {
                Toast.makeText(this, R.string.stop_first, Toast.LENGTH_LONG).show();
                return true;
            }
            saveAll(false);
            Intent intent = new Intent(this, EditorActivity.class);
            intent.putExtra(EXTRA_PROJECT, other.getAbsolutePath());
            startActivity(intent);
            finish();
            return true;
        });
        popup.show();
    }

    /** Menu ⋮. */
    private void showMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenuInflater().inflate(R.menu.editor, popup.getMenu());
        popup.getMenu().findItem(R.id.action_screen).setVisible(hasScreen);
        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_save) {
                saveAll(true);
            } else if (id == R.id.action_console) {
                showConsole();
            } else if (id == R.id.action_screen) {
                setScreenVisible(true);
            } else if (id == R.id.action_close_tab) {
                closeTab(current);
            } else if (id == R.id.action_open_port) {
                askPort();
            } else if (id == R.id.action_ai) {
                openAssistants();
            } else if (id == R.id.action_database) {
                openDatabase();
            } else if (id == R.id.action_projects) {
                finish();
            } else {
                return false;
            }
            return true;
        });
        popup.show();
    }

    /** Abre as Configurações; ao voltar, o onResume aplica letra e tema. */
    private void showSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private boolean themeLaterShown;

    /** Com programa rodando, o tema novo só vale depois (recriar a tela pararia o programa). */
    private void applySettingsOnResume() {
        editor.setTextSize(Settings.getFontSp(this));
        if (running && themeStale() && !themeLaterShown) {
            themeLaterShown = true;
            Toast.makeText(this, R.string.theme_later, Toast.LENGTH_LONG).show();
        }
    }

    // -------------------------------------------------------------- editor

    private void setUpEditor() {
        editor.setColorScheme(PocketScheme.create(this));
        editor.setTypefaceText(Typeface.MONOSPACE);
        editor.setTextSize(Settings.getFontSp(this));
        editor.subscribeEvent(ContentChangeEvent.class, (event, unsubscribe) -> {
            if (!loadingText && current >= 0) {
                OpenFile f = openFiles.get(current);
                if (!f.dirty) {
                    f.dirty = true;
                    updateTabTitle(current);
                }
            }
        });
        editor.subscribeEvent(SelectionChangeEvent.class, (event, unsubscribe) -> updateCursor());

        binding.symbols.bindEditor(editor);
        binding.symbols.setBackgroundColor(Themes.color(this, R.attr.pdSurface));
        binding.symbols.setTextColor(Themes.color(this, R.attr.pdText));
        binding.symbols.addSymbols(SYMBOLS, SYMBOL_INSERTS);
    }

    private void updateCursor() {
        if (current < 0) {
            binding.status.cursorPos.setText("");
            return;
        }
        binding.status.cursorPos.setText(getString(R.string.cursor_pos,
                editor.getCursor().getLeftLine() + 1, editor.getCursor().getLeftColumn() + 1));
    }

    private static boolean isJava(File file) {
        return file.getName().endsWith(".java");
    }

    /** Ícone do arquivo: Java, outra linguagem conhecida ou arquivo comum. */
    private void setFileIcon(ImageView icon, File file) {
        if (isJava(file)) {
            icon.setImageResource(R.drawable.ic_java);
            icon.setImageTintList(null);
        } else if (Language.forFileName(file.getName()) != null) {
            icon.setImageResource(R.drawable.ic_code);
            icon.setImageTintList(ColorStateList.valueOf(Themes.color(this, R.attr.pdAccentLight)));
        } else {
            icon.setImageResource(R.drawable.ic_file);
            icon.setImageTintList(ColorStateList.valueOf(Themes.color(this, R.attr.pdMuted)));
        }
    }

    private void setUpTabs() {
        area.tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                styleTab(tab, true);
                showFile(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
                styleTab(tab, false);
                keepEditorText();
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        area.btnNewTab.setOnClickListener(v -> askNewFile());
    }

    private void styleTab(TabLayout.Tab tab, boolean selected) {
        View v = tab.getCustomView();
        if (v != null) {
            ((TextView) v.findViewById(R.id.tab_title)).setTextColor(
                    Themes.color(this, selected ? R.attr.pdText : R.attr.pdMuted));
        }
    }

    /** Abre um arquivo numa aba nova, ou vai para a aba dele se já estiver aberto. */
    private void openFile(File file) {
        for (int i = 0; i < openFiles.size(); i++) {
            if (openFiles.get(i).file.equals(file)) {
                selectTab(i);
                return;
            }
        }
        try {
            if (!Projects.isEditableText(file)) {
                Toast.makeText(this, R.string.file_not_text, Toast.LENGTH_LONG).show();
                return;
            }
            openFiles.add(new OpenFile(file, Projects.readText(file)));
        } catch (IOException e) {
            Dialogs.error(this, e);
            return;
        }
        TabLayout.Tab tab = area.tabs.newTab().setCustomView(R.layout.item_tab);
        View v = tab.getCustomView();
        if (v != null) {
            ((TextView) v.findViewById(R.id.tab_title)).setText(file.getName());
            setFileIcon(v.findViewById(R.id.tab_icon), file);
            v.findViewById(R.id.tab_close).setOnClickListener(x -> closeTab(tab.getPosition()));
        }
        area.tabs.addTab(tab, false);
        styleTab(tab, false);
        selectTab(openFiles.size() - 1);
        updateEmptyState();
        saveTabs();
    }

    /** Guarda quais abas estão abertas (e qual está na frente) para a próxima vez. */
    private void saveTabs() {
        if (restoringTabs || project == null) {
            return;
        }
        List<String> rel = new ArrayList<>();
        int cur = -1;
        for (int i = 0; i < openFiles.size(); i++) {
            File f = openFiles.get(i).file;
            if (!ProjectTree.isInside(project, f)) {
                continue;
            }
            if (i == current) {
                cur = rel.size();
            }
            rel.add(OpenTabs.relative(project, f));
        }
        getSharedPreferences("tabs", MODE_PRIVATE).edit()
                .putString(project.getName(), OpenTabs.encode(rel, cur)).apply();
    }

    /** Reabre as abas da última vez: só as que ainda existem e são texto. */
    private void restoreTabs() {
        SharedPreferences prefs = getSharedPreferences("tabs", MODE_PRIVATE);
        OpenTabs.Saved saved = OpenTabs.decode(prefs.getString(project.getName(), null));
        File wanted = saved.current >= 0 && saved.current < saved.paths.size()
                ? OpenTabs.resolve(project, saved.paths.get(saved.current)) : null;
        restoringTabs = true;
        try {
            for (String path : saved.paths) {
                File f = OpenTabs.resolve(project, path);
                try {
                    if (f != null && f.isFile() && Projects.isEditableText(f)) {
                        openFile(f);
                    }
                } catch (IOException ignored) {
                    // arquivo ilegível: fica de fora
                }
            }
        } finally {
            restoringTabs = false;
        }
        int pick = openFiles.isEmpty() ? -1 : openFiles.size() - 1;
        for (int i = 0; i < openFiles.size(); i++) {
            if (openFiles.get(i).file.equals(wanted)) {
                pick = i;
            }
        }
        if (pick >= 0) {
            selectTab(pick);
        }
        saveTabs();
    }

    private void selectTab(int index) {
        TabLayout.Tab tab = area.tabs.getTabAt(index);
        if (tab != null && !tab.isSelected()) {
            tab.select();
        } else {
            showFile(index);
        }
    }

    private void showFile(int index) {
        if (index == current) {
            return;
        }
        current = index;
        saveTabs();
        File file = openFiles.get(index).file;
        loadingText = true;
        Syntax syntax = Syntax.forFileName(file.getName());
        if (isJava(file)) {
            editor.setEditorLanguage(new JavaLanguage());
        } else if (syntax != null) {
            editor.setEditorLanguage(new SyntaxLanguage(syntax));
        } else {
            editor.setEditorLanguage(new EmptyLanguage());
        }
        editor.setText(openFiles.get(index).text);
        loadingText = false;
        Language language = Language.forFileName(file.getName());
        binding.status.language.setText(language != null ? language.label
                : getString(R.string.language_text));
        updateCursor();
        if (treeAdapter != null) {
            treeAdapter.notifyDataSetChanged();
        }
    }

    /** Guarda o texto do editor no modelo da aba atual. */
    private void keepEditorText() {
        if (current >= 0 && current < openFiles.size()) {
            openFiles.get(current).text = editor.getText().toString();
        }
    }

    private void closeTab(int index) {
        if (index < 0 || index >= openFiles.size()) {
            return;
        }
        saveAll(false);
        boolean wasCurrent = index == current;
        openFiles.remove(index);
        if (wasCurrent) {
            current = -1;
        } else if (index < current) {
            current--;
        }
        area.tabs.removeTabAt(index);
        if (openFiles.isEmpty()) {
            current = -1;
            loadingText = true;
            editor.setText("");
            loadingText = false;
        } else if (wasCurrent || current < 0) {
            int next = Math.min(index, openFiles.size() - 1);
            TabLayout.Tab tab = area.tabs.getTabAt(next);
            if (tab != null && tab.isSelected()) {
                showFile(next);
            } else {
                selectTab(next);
            }
        }
        updateEmptyState();
        if (treeAdapter != null) {
            treeAdapter.notifyDataSetChanged();
        }
        saveTabs();
    }

    private void updateTabTitle(int index) {
        TabLayout.Tab tab = area.tabs.getTabAt(index);
        if (tab != null && tab.getCustomView() != null) {
            OpenFile f = openFiles.get(index);
            ((TextView) tab.getCustomView().findViewById(R.id.tab_title))
                    .setText(f.dirty ? "● " + f.file.getName() : f.file.getName());
        }
    }

    private void updateEmptyState() {
        boolean empty = openFiles.isEmpty();
        area.noFile.setVisibility(empty ? View.VISIBLE : View.GONE);
        editor.setEditable(!empty);
        if (empty) {
            binding.status.language.setText("");
        }
        updateCursor();
    }

    /** Grava no disco todos os arquivos alterados. */
    private boolean saveAll(boolean showToast) {
        keepEditorText();
        boolean ok = true;
        for (int i = 0; i < openFiles.size(); i++) {
            OpenFile f = openFiles.get(i);
            if (!f.dirty) {
                continue;
            }
            try {
                Projects.writeText(f.file, f.text);
                f.dirty = false;
                updateTabTitle(i);
            } catch (IOException e) {
                ok = false;
                Dialogs.error(this, e);
            }
        }
        if (showToast && ok) {
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show();
        }
        return ok;
    }

    // --------------------------------------------------------------- busca

    private void setUpSearch() {
        area.searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                runSearch();
            }
        });
        area.searchInput.setOnEditorActionListener((v, actionId, event) -> {
            // Enter de teclado físico chega duas vezes (apertar e soltar).
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) {
                searchStep(true);
            }
            return true;
        });
        area.searchNext.setOnClickListener(v -> searchStep(true));
        area.searchPrev.setOnClickListener(v -> searchStep(false));
        area.searchClose.setOnClickListener(v -> closeSearch());
        editor.subscribeEvent(PublishSearchResultEvent.class,
                (event, unsubscribe) -> runOnUiThread(this::updateSearchCount));
    }

    /** Vai para a próxima (ou anterior) ocorrência e atualiza o contador depois que ela é marcada. */
    private void searchStep(boolean forward) {
        if (!editor.getSearcher().hasQuery()) {
            return;
        }
        if (forward) {
            editor.getSearcher().gotoNext();
        } else {
            editor.getSearcher().gotoPrevious();
        }
        editor.post(() -> {
            updateSearchCount();
            updateCursor();
        });
    }

    private void openSearch() {
        searchOpen = true;
        updatePanels();
        area.searchInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(area.searchInput, InputMethodManager.SHOW_IMPLICIT);
        }
        runSearch();
    }

    private void closeSearch() {
        searchOpen = false;
        editor.getSearcher().stopSearch();
        hideKeyboard();
        updatePanels();
    }

    private void runSearch() {
        String query = area.searchInput.getText().toString();
        if (query.isEmpty() || current < 0) {
            editor.getSearcher().stopSearch();
            area.searchCount.setText("");
            return;
        }
        editor.getSearcher().search(query, new EditorSearcher.SearchOptions(true, false));
    }

    private void updateSearchCount() {
        EditorSearcher s = editor.getSearcher();
        if (!s.hasQuery()) {
            area.searchCount.setText("");
            return;
        }
        int total = s.getMatchedPositionCount();
        int index = s.getCurrentMatchedPositionIndex();
        if (total == 0) {
            area.searchCount.setText(R.string.search_none);
        } else if (index < 0) {
            area.searchCount.setText(getString(R.string.search_total, total));
        } else {
            area.searchCount.setText(getString(R.string.search_count, index + 1, total));
        }
    }

    // ---------------------------------------------------------- explorador

    /** Lista do explorador: recuo, seta de pasta, ícone e nome. */
    private final class TreeAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return tree.size();
        }

        @Override
        public Object getItem(int position) {
            return tree.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View view, ViewGroup parent) {
            if (view == null) {
                view = getLayoutInflater().inflate(R.layout.item_tree, parent, false);
            }
            ProjectTree.Node e = tree.get(position);
            int dp = Math.round(getResources().getDisplayMetrics().density);
            view.setPadding((6 + 20 * e.depth) * dp, 0, 8 * dp, 0);
            ImageView chevron = view.findViewById(R.id.tree_chevron);
            ImageView icon = view.findViewById(R.id.tree_icon);
            TextView name = view.findViewById(R.id.tree_name);
            name.setText(e.file.getName());
            boolean open;
            if (e.dir) {
                chevron.setVisibility(View.VISIBLE);
                chevron.setImageResource(collapsed.contains(e.file.getAbsolutePath())
                        ? R.drawable.ic_chevron_right : R.drawable.ic_chevron_down);
                icon.setImageResource(R.drawable.ic_folder);
                icon.setImageTintList(ColorStateList.valueOf(
                        Themes.color(EditorActivity.this, R.attr.pdFolder)));
                open = e.file.equals(selectedDir);
            } else {
                chevron.setVisibility(View.INVISIBLE);
                setFileIcon(icon, e.file);
                open = current >= 0 && current < openFiles.size()
                        && openFiles.get(current).file.equals(e.file);
            }
            view.setBackgroundResource(open ? R.drawable.bg_tree_selected : 0);
            return view;
        }
    }

    private void setUpFileTree() {
        treeAdapter = new TreeAdapter();
        files.fileList.setAdapter(treeAdapter);
        files.fileList.setOnItemClickListener((parent, view, pos, id) -> {
            ProjectTree.Node node = tree.get(pos);
            File file = node.file;
            if (node.dir) {
                String path = file.getAbsolutePath();
                if (!collapsed.remove(path)) {
                    collapsed.add(path);
                }
                selectedDir = file;
                refreshTree();
            } else {
                selectedDir = null;
                openFile(file);
                if (!wide) {
                    filesOpen = false;
                    updatePanels();
                }
            }
        });
        files.fileList.setOnItemLongClickListener((parent, view, pos, id) -> {
            ProjectTree.Node node = tree.get(pos);
            File file = node.file;
            String[] options = node.dir
                    ? new String[]{getString(R.string.new_here_folder), getString(R.string.new_here_file),
                    getString(R.string.import_here), getString(R.string.rename),
                    getString(R.string.delete)}
                    : new String[]{getString(R.string.rename), getString(R.string.delete)};
            new AlertDialog.Builder(this)
                    .setTitle(file.getName())
                    .setItems(options, (d, choice) -> {
                        int which = node.dir ? choice - 3 : choice;
                        if (which == -3) {
                            askNewFolder(file);
                        } else if (which == -2) {
                            askNewFile(file);
                        } else if (which == -1) {
                            importFiles(file);
                        } else if (which == 0) {
                            // Em Java só o nome da classe; nos outros, o nome inteiro.
                            String name = isJava(file) && file.isFile()
                                    ? file.getName().substring(0, file.getName().length() - 5)
                                    : file.getName();
                            Dialogs.askText(this, R.string.rename, R.string.rename_hint, name,
                                    newName -> renameFile(file, newName));
                        } else {
                            Dialogs.confirm(this, getString(R.string.file_delete_confirm, file.getName()),
                                    () -> deleteFile(file));
                        }
                    })
                    .show();
            return true;
        });
        files.filesToggle.setOnClickListener(v -> {
            filesOpen = false;
            updatePanels();
        });
        files.filesHeader.setOnClickListener(v -> {
            if (!wide) {
                filesOpen = false;
                updatePanels();
            }
        });
        files.filesAdd.setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(this, files.filesAdd);
            menu.getMenu().add(0, 1, 0, R.string.new_file);
            menu.getMenu().add(0, 2, 1, R.string.new_folder);
            menu.getMenu().add(0, 3, 2, R.string.import_from_phone);
            menu.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) {
                    askNewFile();
                } else if (item.getItemId() == 2) {
                    askNewFolder(newItemDir());
                } else {
                    importFiles(selectedDir != null && selectedDir.isDirectory() ? selectedDir : project);
                }
                return true;
            });
            menu.show();
        });
        files.btnNewClass.setOnClickListener(v -> askNewFile());
        files.btnNewPackage.setOnClickListener(v -> askNewFolder(newItemDir()));
        refreshTree();
    }

    /** Onde nasce o próximo arquivo ou pasta: a pasta escolhida, a do arquivo aberto ou a do código. */
    private File newItemDir() {
        File open = current >= 0 && current < openFiles.size() ? openFiles.get(current).file : null;
        return ProjectTree.targetDir(project, selectedDir, open);
    }

    /** Abre as pastas de cima de {@code f}, para ele aparecer na árvore. */
    private void expandAround(File f) {
        File dir = f.getParentFile();
        while (dir != null && ProjectTree.isInside(project, dir) && !dir.equals(project)) {
            collapsed.remove(dir.getAbsolutePath());
            dir = dir.getParentFile();
        }
    }

    private void askNewFolder(File parent) {
        Dialogs.askText(this, R.string.new_folder_title, R.string.new_folder_hint_path, null, name -> {
            try {
                File dir = Projects.createFolder(project, parent, name);
                // A pasta nova aparece aberta e selecionada na árvore.
                expandAround(dir);
                collapsed.remove(dir.getAbsolutePath());
                selectedDir = dir;
                refreshTree();
                for (int i = 0; i < tree.size(); i++) {
                    if (tree.get(i).file.equals(dir)) {
                        files.fileList.setSelection(i);
                        break;
                    }
                }
                Toast.makeText(this, getString(R.string.folder_created, relative(dir)),
                        Toast.LENGTH_SHORT).show();
            } catch (IOException e) {
                Dialogs.error(this, e);
            }
        });
    }

    private void askNewFile() {
        askNewFile(newItemDir());
    }

    private void askNewFile(File dir) {
        Dialogs.askText(this, R.string.new_file_title, R.string.new_file_hint, null, name -> {
            try {
                File file = Projects.createFile(project, dir, name);
                expandAround(file);
                refreshTree();
                openFile(file);
                if (!wide) {
                    filesOpen = false;
                    updatePanels();
                }
            } catch (IOException e) {
                Dialogs.error(this, e);
            }
        });
    }

    /** Caminho relativo ao projeto, para mostrar ao usuário. */
    private String relative(File f) {
        return f.equals(project) ? getString(R.string.project_root)
                : project.toPath().relativize(f.toPath()).toString().replace(File.separatorChar, '/');
    }

    // ------------------------------------------------- importar do celular

    /** Seletor de arquivos do Android, com vários de uma vez. */
    private final ActivityResultLauncher<String[]> importPicker =
            registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(),
                    this::onFilesPicked);
    private File importTarget;

    /** Abre o seletor; os arquivos escolhidos vão para {@code dir}. */
    private void importFiles(File dir) {
        importTarget = dir;
        importPicker.launch(new String[]{"*/*"});
    }

    /** Um .zip escolhido, já copiado para a pasta temporária do app. */
    private static final class PickedZip {
        final String name;
        final File temp;

        PickedZip(String name, File temp) {
            this.name = name;
            this.temp = temp;
        }
    }

    private void onFilesPicked(List<Uri> uris) {
        if (uris == null || uris.isEmpty()) {
            return;
        }
        final File dir = importTarget != null && importTarget.isDirectory()
                && ProjectTree.isInside(project, importTarget) ? importTarget : project;
        ImportProgress progress = new ImportProgress(this, R.string.import_files_progress);
        progress.show();
        new Thread(() -> {
            List<PickedZip> zips = new ArrayList<>();
            int copied = 0;
            int jars = 0;
            IOException error = null;
            try {
                for (Uri uri : uris) {
                    if (progress.isCancelled()) {
                        throw new IOException(getString(R.string.import_cancelled));
                    }
                    String name = Importer.cleanFileName(
                            PhoneImport.displayName(getContentResolver(), uri));
                    progress.update(name);
                    String lower = name.toLowerCase(Locale.ROOT);
                    if (lower.endsWith(".zip")) {
                        File tmp = File.createTempFile("import", ".zip", getCacheDir());
                        PhoneImport.copyUriToFile(getContentResolver(), uri, tmp);
                        zips.add(new PickedZip(name, tmp));
                        continue;
                    }
                    boolean jar = lower.endsWith(".jar");
                    File to = jar ? new File(project, "lib") : dir;
                    if (!to.isDirectory() && !to.mkdirs()) {
                        throw new IOException("Não consegui criar " + to);
                    }
                    PhoneImport.copyUriToFile(getContentResolver(), uri,
                            new File(to, Importer.uniqueName(to, name)));
                    copied++;
                    if (jar) {
                        jars++;
                    }
                }
            } catch (IOException e) {
                error = e;
            }
            progress.dismiss();
            final int copiedFinal = copied;
            final int jarsFinal = jars;
            final IOException errorFinal = error;
            runOnUiThread(() -> {
                if (isDestroyed()) {
                    for (PickedZip z : zips) {
                        //noinspection ResultOfMethodCallIgnored
                        z.temp.delete();
                    }
                    return;
                }
                expandAround(new File(dir, "x"));
                collapsed.remove(dir.getAbsolutePath());
                refreshTree();
                if (errorFinal != null) {
                    for (PickedZip z : zips) {
                        //noinspection ResultOfMethodCallIgnored
                        z.temp.delete();
                    }
                    Dialogs.error(this, errorFinal);
                    return;
                }
                if (jarsFinal > 0) {
                    Toast.makeText(this, R.string.import_lib_added, Toast.LENGTH_LONG).show();
                } else if (copiedFinal > 0) {
                    Toast.makeText(this, getString(R.string.import_files_done, copiedFinal,
                            relative(dir)), Toast.LENGTH_LONG).show();
                }
                askAboutZips(zips, dir);
            });
        }).start();
    }

    /** Para cada .zip: extrair aqui ou só copiar o arquivo. */
    private void askAboutZips(List<PickedZip> zips, File dir) {
        if (zips.isEmpty()) {
            return;
        }
        PickedZip zip = zips.remove(0);
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.import_zip_ask, zip.name, relative(dir)))
                .setPositiveButton(R.string.import_zip_extract, (d, w) -> {
                    ImportProgress progress = new ImportProgress(this, R.string.import_extracting);
                    progress.show();
                    new Thread(() -> {
                        int n = 0;
                        IOException error = null;
                        try {
                            n = Importer.extractZip(zip.temp, dir, false, (count, path) -> {
                                if (progress.isCancelled()) {
                                    throw new IOException(getString(R.string.import_cancelled));
                                }
                                progress.update(getString(R.string.import_copying, count, path));
                            });
                        } catch (IOException e) {
                            error = e;
                        }
                        //noinspection ResultOfMethodCallIgnored
                        zip.temp.delete();
                        progress.dismiss();
                        final int count = n;
                        final IOException err = error;
                        runOnUiThread(() -> {
                            if (isDestroyed()) {
                                return;
                            }
                            refreshTree();
                            if (err != null) {
                                Dialogs.error(this, err);
                            } else {
                                Toast.makeText(this, getString(R.string.import_zip_extracted, count,
                                        relative(dir)), Toast.LENGTH_LONG).show();
                            }
                            askAboutZips(zips, dir);
                        });
                    }).start();
                })
                .setNegativeButton(R.string.import_zip_copy, (d, w) -> {
                    try {
                        File out = new File(dir, Importer.uniqueName(dir, zip.name));
                        java.nio.file.Files.copy(zip.temp.toPath(), out.toPath());
                        refreshTree();
                    } catch (IOException e) {
                        Dialogs.error(this, e);
                    }
                    //noinspection ResultOfMethodCallIgnored
                    zip.temp.delete();
                    askAboutZips(zips, dir);
                })
                .setOnCancelListener(d -> {
                    //noinspection ResultOfMethodCallIgnored
                    zip.temp.delete();
                    for (PickedZip z : zips) {
                        //noinspection ResultOfMethodCallIgnored
                        z.temp.delete();
                    }
                })
                .show();
    }

    private void refreshTree() {
        tree.clear();
        tree.addAll(ProjectTree.build(project, collapsed, MAX_TREE_ENTRIES));
        if (treeAdapter != null) {
            treeAdapter.notifyDataSetChanged();
        }
    }

    private void renameFile(File file, String newName) {
        saveAll(false);
        File target;
        try {
            target = Projects.rename(project, file, newName);
        } catch (IOException e) {
            Dialogs.error(this, e);
            return;
        }
        if (selectedDir != null && !selectedDir.exists()) {
            selectedDir = null;
        }
        // Abas abertas passam a apontar para o caminho novo e relêem o texto,
        // porque o nome da classe ou do pacote pode ter mudado no arquivo.
        String oldPath = file.getAbsolutePath();
        for (int i = 0; i < openFiles.size(); i++) {
            OpenFile f = openFiles.get(i);
            String path = f.file.getAbsolutePath();
            if (path.equals(oldPath) || path.startsWith(oldPath + File.separator)) {
                f.file = new File(target.getAbsolutePath() + path.substring(oldPath.length()));
                try {
                    f.text = Projects.readText(f.file);
                } catch (IOException e) {
                    Dialogs.error(this, e);
                }
                f.dirty = false;
                updateTabTitle(i);
                TabLayout.Tab tab = area.tabs.getTabAt(i);
                if (tab != null && tab.getCustomView() != null) {
                    setFileIcon(tab.getCustomView().findViewById(R.id.tab_icon), f.file);
                }
                if (i == current) {
                    // Mostra de novo: realce, ícone e linguagem dependem do nome.
                    int c = current;
                    current = -1;
                    showFile(c);
                }
            }
        }
        refreshTree();
        saveTabs();
    }

    private void deleteFile(File file) {
        // Fecha as abas dos arquivos que vão sumir.
        String path = file.getAbsolutePath();
        for (int i = openFiles.size() - 1; i >= 0; i--) {
            String open = openFiles.get(i).file.getAbsolutePath();
            if (open.equals(path) || open.startsWith(path + File.separator)) {
                openFiles.get(i).dirty = false;
                closeTab(i);
            }
        }
        Projects.delete(file);
        if (selectedDir != null && !selectedDir.exists()) {
            selectedDir = null;
        }
        refreshTree();
    }

    // ------------------------------------------------------------- console

    private void setUpConsole() {
        consoleUi.consoleClose.setOnClickListener(v -> {
            consoleOpen = false;
            updatePanels();
        });
        consoleUi.consoleSend.setOnClickListener(v -> sendInput());
        consoleUi.consoleInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_NULL) {
                // Enter de teclado físico chega duas vezes (apertar e soltar).
                if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) {
                    sendInput();
                }
                return true;
            }
            return false;
        });
        binding.status.statusProblems.setOnClickListener(v -> showConsole());
        area.fabRun.setOnClickListener(v -> {
            if (running) {
                stop();
            } else {
                run();
            }
        });
    }

    private void showConsole() {
        consoleOpen = true;
        if (!wide) {
            filesOpen = false;
        }
        updatePanels();
    }

    /**
     * Para o programa. Se ele ainda nem começou (esperando a tela virtual),
     * cancela a espera.
     */
    private void stop() {
        if (process != null) {
            // Se já morreu, o aviso de saída ainda vai chegar e cuida do resto.
            if (process.isAlive()) {
                process.kill();
            }
            return;
        }
        running = false;
        setScreenVisible(false);
        appendConsole(getString(R.string.console_killed));
        consoleUi.consoleTitle.setText(R.string.console);
        updateRunButton();
        setStatusOk();
    }

    private void run() {
        if (running) {
            return;
        }
        if (!saveAll(false)) {
            return;
        }
        Runner.Target target;
        boolean gui = false;
        try {
            File open = current >= 0 ? openFiles.get(current).file : null;
            target = Runner.find(project, open);
            if (target != null) {
                try {
                    // Qualquer linguagem: Swing, tkinter, pygame, SDL2, GTK, LÖVE...
                    gui = Gui.detect(project, target) != null;
                } catch (IOException e) {
                    gui = false;
                }
            }
        } catch (IOException e) {
            Dialogs.error(this, e);
            return;
        }
        if (target == null) {
            Toast.makeText(this, R.string.no_main, Toast.LENGTH_LONG).show();
            return;
        }
        runningLanguage = target.language;
        webFromOutput = false;

        final int id = ++runToken;
        if (outBatcher != null) {
            outBatcher.discard();
        }
        process = null;
        console.setLength(0);
        consoleUi.consoleOutput.setText("");
        consoleUi.consoleTitle.setText(R.string.console_running);
        showConsole();
        setStatus(R.drawable.ic_play, getString(R.string.status_running));

        if (!gui) {
            launch(target, null, id);
            if (running && target.language == Language.WEB) {
                showWeb(Runner.webUrl(project, target.entry));
            }
            return;
        }
        // Mostra a área da tela e espera ela ser medida: o tamanho da tela
        // virtual depende do espaço que sobrou com o console aberto.
        stopScreen();
        setScreenVisible(true);
        running = true;
        updateRunButton();
        final Runner.Target t = target;
        area.screen.getViewTreeObserver().addOnPreDrawListener(
                new ViewTreeObserver.OnPreDrawListener() {
                    @Override
                    public boolean onPreDraw() {
                        area.screen.getViewTreeObserver().removeOnPreDrawListener(this);
                        // Parou durante a espera: não inicia o programa.
                        if (!running || id != runToken) {
                            return true;
                        }
                        launch(t, screenSize(), id);
                        return true;
                    }
                });
    }

    /** Inicia o programa; com {@code screenSize}, também a tela virtual (qualquer linguagem com janela). */
    private void launch(Runner.Target target, String screenSize, int id) {
        boolean gui = screenSize != null;
        running = true;
        try {
            String command = Runner.buildCommand(project, linux.toLinuxPath(project), target,
                    Settings.getMaxMemoryMb(this), screenSize);
            final OutputBatcher out = new OutputBatcher(text -> {
                if (id == runToken) {
                    appendConsole(text);
                    openWebFromOutput();
                }
            });
            outBatcher = out;
            process = linux.start(command, new LinuxProcess.Listener() {
                @Override
                public void onOutput(String text) {
                    if (id == runToken) {
                        out.add(text);
                    }
                }

                @Override
                public void onExit(int exitCode) {
                    runOnUiThread(() -> {
                        // Aviso de uma execução antiga: não mexe na nova.
                        if (id != runToken) {
                            return;
                        }
                        out.flush();
                        onProgramExit(exitCode);
                    });
                }
            });
        } catch (IOException e) {
            appendConsole("Erro ao iniciar: " + e.getMessage() + "\n");
            consoleUi.consoleTitle.setText(R.string.console);
            running = false;
            updateRunButton();
            setStatusOk();
            return;
        }
        if (gui) {
            startScreen();
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        updateRunButton();
    }

    private void onProgramExit(int exitCode) {
        running = false;
        if (vnc != null) {
            // Para de tentar conectar, mas a última imagem continua visível.
            vnc.close();
            area.screenTitle.setText(R.string.screen_title_ended);
        }
        if ((runningLanguage == Language.WEB || webFromOutput) && hasWeb) {
            area.webTitle.setText(R.string.web_title_stopped);
        }
        boolean killed = process != null && process.wasKilled();
        appendConsole(killed ? getString(R.string.console_killed)
                : getString(R.string.console_exit, exitCode));
        consoleUi.consoleTitle.setText(R.string.console);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        updateRunButton();

        int errors = runningLanguage == null ? 0 : runningLanguage.countErrors(console);
        if (errors > 0) {
            setStatus(R.drawable.ic_error_circle,
                    getResources().getQuantityString(R.plurals.status_errors, errors, errors));
        } else if (!killed && exitCode != 0 && runningLanguage != null
                && runningLanguage.compiles() && console.indexOf("> Executando") < 0) {
            // O compilador falhou sem uma linha de erro que a gente reconheça.
            setStatus(R.drawable.ic_error_circle, getString(R.string.status_failed));
        } else {
            setStatusOk();
        }
    }

    /**
     * Servidor web do programa (Spring Boot e outros) avisou a porta na saída:
     * abre a prévia sozinha, uma vez por execução.
     */
    private void openWebFromOutput() {
        if (webFromOutput || runningLanguage == Language.WEB) {
            return;
        }
        // Só o fim do console: a linha do servidor acabou de chegar.
        int from = Math.max(0, console.length() - 2000);
        int port = Runner.serverPortIn(console.subSequence(from, console.length()));
        if (port > 0) {
            webFromOutput = true;
            showWeb(Runner.serverUrl(port));
        }
    }

    private void setStatusOk() {
        setStatus(R.drawable.ic_check_circle, getString(R.string.status_ok));
    }

    private void setStatus(int icon, String text) {
        binding.status.statusIcon.setImageResource(icon);
        if (icon == R.drawable.ic_play) {
            binding.status.statusIcon.setImageTintList(android.content.res.ColorStateList.valueOf(
                    Themes.color(this, R.attr.pdAccentLight)));
        } else {
            binding.status.statusIcon.setImageTintList(null);
        }
        binding.status.statusText.setText(text);
    }

    private void sendInput() {
        String text = consoleUi.consoleInput.getText().toString();
        consoleUi.consoleInput.setText("");
        consoleUi.consoleInput.requestFocus(); // a próxima entrada continua indo para o campo
        if (process == null || !process.isAlive()) {
            return;
        }
        if (outBatcher != null) {
            outBatcher.flush();
        }
        appendConsole(text + "\n"); // eco: o terminal não mostra o que foi digitado
        try {
            process.write(text + "\n");
        } catch (IOException e) {
            appendConsole("> Não deu para enviar: " + e.getMessage() + "\n");
        }
    }

    private void appendConsole(String text) {
        console.append(text);
        if (console.length() > MAX_CONSOLE_CHARS) {
            console.delete(0, console.length() - MAX_CONSOLE_CHARS);
        }
        consoleUi.consoleOutput.setText(console);
        Scrolls.scrollToBottom(consoleUi.consoleScroll);
    }

    /** O botão roxo vira "parar" enquanto o programa roda. */
    private void updateRunButton() {
        area.fabRun.setImageResource(running ? R.drawable.ic_stop : R.drawable.ic_play);
        area.fabRun.setContentDescription(getString(running ? R.string.action_stop : R.string.action_run));
        area.fabRun.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Themes.color(this, running ? R.attr.pdError : R.attr.pdAccent)));
    }

    // -------------------------------------------------------- tela virtual

    private void setUpScreen() {
        area.screenClose.setOnClickListener(v -> setScreenVisible(false));
        area.screenKeyboard.setOnClickListener(v -> area.screen.showKeyboard());
        area.screenFit.setOnClickListener(v -> area.screen.resetZoom());
        area.screen.setTouchpadMode(Settings.isTouchpad(this));
        updateModeButton();
        area.screenMode.setOnClickListener(v -> {
            boolean touchpad = !Settings.isTouchpad(this);
            Settings.setTouchpad(this, touchpad);
            area.screen.setTouchpadMode(touchpad);
            updateModeButton();
            Toast.makeText(this, getString(R.string.screen_mode_now, modeLabel(touchpad)),
                    Toast.LENGTH_SHORT).show();
        });
        binding.status.statusScreen.setOnClickListener(v -> setScreenVisible(true));
    }

    private String modeLabel(boolean touchpad) {
        return getString(touchpad ? R.string.screen_mode_touchpad : R.string.screen_mode_direct);
    }

    private void updateModeButton() {
        area.screenMode.setContentDescription(modeLabel(Settings.isTouchpad(this)));
    }

    /** Mostra ou esconde a tela do programa; a página Web nunca fica junto com ela. */
    private void setScreenVisible(boolean show) {
        area.screenPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            area.webPanel.setVisibility(View.GONE);
        }
        if (screenWatch != null) {
            long now = SystemClock.uptimeMillis();
            if (show) {
                screenWatch.panelShown(now);
            } else {
                screenWatch.panelHidden(now);
            }
        }
        updateChips();
    }

    /** Atalhos "Tela" e "Página" na barra de status, quando o painel está escondido. */
    private void updateChips() {
        boolean screenChip = hasScreen && area.screenPanel.getVisibility() != View.VISIBLE;
        boolean webChip = hasWeb && area.webPanel.getVisibility() != View.VISIBLE;
        boolean unseen = screenChip && screenWatch != null && screenWatch.hasUnseen();
        int state = (screenChip ? 1 : 0) | (webChip ? 2 : 0) | (unseen ? 4 : 0);
        if (state == chipState) {
            return;
        }
        chipState = state;
        binding.status.statusScreen.setVisibility(screenChip ? View.VISIBLE : View.GONE);
        binding.status.statusWeb.setVisibility(webChip ? View.VISIBLE : View.GONE);
        TextView chip = binding.status.statusScreen;
        int accent = Themes.color(this, R.attr.pdAccent);
        int onAccent = Themes.color(this, R.attr.pdOnAccent);
        int text = Themes.color(this, R.attr.pdText);
        chip.setBackgroundTintList(unseen ? ColorStateList.valueOf(accent) : null);
        chip.setTextColor(unseen ? onAccent : text);
        chip.setCompoundDrawableTintList(ColorStateList.valueOf(unseen ? onAccent : text));
    }

    /**
     * Tamanho da tela virtual: com a mesma proporção da área da tela, mas com
     * pelo menos 1024x768, porque janelas Swing costumam ter 800x600 ou mais
     * e ficavam cortadas. Ela aparece inteira; para ler detalhes, zoom com
     * dois dedos.
     */
    private String screenSize() {
        return screenSize(area.screen.getWidth(), area.screen.getHeight());
    }

    static String screenSize(int viewW, int viewH) {
        int w = Math.max(1, viewW / 2);
        int h = Math.max(1, viewH / 2);
        float grow = Math.max(1f, Math.max(MIN_SCREEN_W / (float) w, MIN_SCREEN_H / (float) h));
        w = Math.round(w * grow);
        h = Math.round(h * grow);
        // Sem exagero: telas muito altas (celular em pé) ficariam minúsculas.
        w = Math.min(w, 2048);
        h = Math.min(h, 2048);
        return (w & ~1) + "x" + (h & ~1);
    }

    /** Mostra a tela e conecta no Xvnc assim que ele subir. */
    private void startScreen() {
        stopScreen();
        area.screenTitle.setText(R.string.screen_title);
        area.screen.setMessage(getString(R.string.screen_starting));
        area.screen.resetZoom();
        screenWatch = new ScreenWatch(1500, 0.2f, 10000);
        hasScreen = true;
        setScreenVisible(true);
        vnc = new VncClient(new VncClient.Listener() {
            @Override
            public void onFrame() {
                area.screen.onFrame();
            }

            @Override
            public void onRect(int x, int y, int w, int h) {
                VncClient c = vnc;
                if (c == null) {
                    return;
                }
                int sw = c.getWidth();
                int sh = c.getHeight();
                long now = SystemClock.uptimeMillis();
                runOnUiThread(() -> {
                    ScreenWatch watch = screenWatch;
                    if (watch == null) {
                        return;
                    }
                    boolean hidden = area.screenPanel.getVisibility() != View.VISIBLE;
                    boolean open = watch.onRect(w, h, sw, sh, now);
                    if (hidden && open) {
                        setScreenVisible(true);
                        Toast.makeText(EditorActivity.this, R.string.screen_back,
                                Toast.LENGTH_SHORT).show();
                    } else {
                        updateChips();
                    }
                });
            }

            @Override
            public void onClosed(String reason) {
                // A última imagem continua na tela até o próximo Executar.
            }
        });
        area.screen.setClient(vnc);
        vnc.connectInBackground("127.0.0.1", Projects.VNC_PORT);
    }

    private void stopScreen() {
        if (vnc != null) {
            vnc.close();
            vnc = null;
        }
    }

    // ---------------------------------------------------------------- Web

    private void setUpWeb() {
        WebSettings ws = area.webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        area.webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        WebResourceError error) {
                // O servidor pode demorar a subir: tenta de novo por alguns segundos.
                if (request.isForMainFrame() && webRetries < WEB_MAX_RETRIES && webUrl != null) {
                    webRetries++;
                    view.postDelayed(() -> {
                        if (webUrl != null) {
                            view.loadUrl(webUrl);
                        }
                    }, 400);
                }
            }
        });
        area.webReload.setOnClickListener(v -> {
            area.webView.clearCache(true);
            area.webView.reload();
        });
        area.webOpen.setOnClickListener(v -> {
            if (webUrl == null) {
                return;
            }
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)));
            } catch (ActivityNotFoundException e) {
                Dialogs.error(this, e);
            }
        });
        area.webClose.setOnClickListener(v -> setWebVisible(false));
        binding.status.statusWeb.setOnClickListener(v -> setWebVisible(true));
    }

    /** Mostra ou esconde a página; ela nunca fica junto com a tela do programa. */
    private void setWebVisible(boolean show) {
        area.webPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show && area.screenPanel.getVisibility() == View.VISIBLE) {
            setScreenVisible(false);
        }
        updateChips();
    }

    /** Abre o painel da página e carrega o endereço. */
    private void showWeb(String url) {
        webUrl = url;
        webRetries = 0;
        hasWeb = true;
        area.webTitle.setText(R.string.web_title);
        setWebVisible(true);
        area.webView.clearCache(true);
        area.webView.loadUrl(url);
    }

    /** Menu ⋮: ver a página de um servidor que o programa abriu (Flask, Node e outros). */
    private void askPort() {
        Dialogs.askText(this, R.string.open_port_title, R.string.open_port_hint, null, text -> {
            int port;
            try {
                port = Integer.parseInt(text.trim());
            } catch (NumberFormatException e) {
                port = 0;
            }
            if (port < 1 || port > 65535) {
                Toast.makeText(this, R.string.open_port_invalid, Toast.LENGTH_SHORT).show();
                return;
            }
            showWeb("http://127.0.0.1:" + port + "/");
        });
    }
}
