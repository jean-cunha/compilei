package com.example.linha.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.NotificationManagerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.linha.R;
import com.example.linha.databinding.ActivityProjectsBinding;
import com.example.linha.databinding.ItemShortcutBinding;
import com.example.linha.linux.LinuxService;
import com.example.linha.linux.ProotEnvironment;
import com.example.linha.project.Git;
import com.example.linha.project.Gui;
import com.example.linha.project.Importer;
import com.example.linha.project.Language;
import com.example.linha.project.Maven;
import com.example.linha.project.Projects;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lista de projetos: abrir, criar e apagar. */
public class ProjectsActivity extends BaseActivity {

    /** Um projeto da lista; {@code info} chega depois, calculado fora da thread principal. */
    private static final class Row {
        final File dir;
        ProjectInfo info;

        Row(File dir) {
            this.dir = dir;
        }
    }

    private ActivityProjectsBinding binding;
    private File projectsDir;
    private final List<Row> rows = new ArrayList<>();
    private ProjectAdapter adapter;
    private int refreshGeneration;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService infoExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService importExecutor = Executors.newSingleThreadExecutor();

    /** Seletor de pastas do Android: o projeto inteiro vem de uma pasta do celular. */
    private final ActivityResultLauncher<Uri> folderPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(),
                    this::importFolder);
    /** Seletor de arquivos: o projeto vem de um .zip. */
    private final ActivityResultLauncher<String[]> zipPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::importZip);

    @Override
    protected boolean usesOwnTopBar() {
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProjectsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setTitle(R.string.projects_title);
        // Canal da notificação do serviço em primeiro plano (decisão 008).
        LinuxService.createChannel(this);
        askForNotificationsOnce();

        projectsDir = new ProotEnvironment(this).getProjectsDir();
        //noinspection ResultOfMethodCallIgnored
        projectsDir.mkdirs();

        binding.brand.setText(Brand.wordmark(this));
        binding.btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        addShortcut(R.drawable.ic_terminal, R.string.action_terminal,
                () -> startActivity(new Intent(this, TerminalActivity.class)));
        addShortcut(R.drawable.ic_database, R.string.shortcut_database,
                () -> startActivity(new Intent(this, DatabaseActivity.class)));
        addShortcut(R.drawable.ic_ai, R.string.shortcut_assistants,
                () -> startActivity(new Intent(this, AssistantsActivity.class)));
        addShortcut(R.drawable.ic_git, R.string.shortcut_clone,
                () -> Dialogs.askText(this, R.string.action_clone, R.string.git_clone_url_hint, null, this::clone));

        adapter = new ProjectAdapter();
        binding.list.setLayoutManager(new LinearLayoutManager(this));
        binding.list.setAdapter(adapter);
        binding.fabNew.setOnClickListener(v -> chooseStart());
    }

    private void addShortcut(int icon, int label, Runnable action) {
        ItemShortcutBinding item = ItemShortcutBinding.inflate(getLayoutInflater(), binding.shortcuts, false);
        item.shortcutIcon.setImageResource(icon);
        item.shortcutLabel.setText(label);
        item.getRoot().setOnClickListener(v -> action.run());
        if (binding.shortcuts.getChildCount() > 0) {
            ((ViewGroup.MarginLayoutParams) item.getRoot().getLayoutParams()).setMarginStart(
                    Math.round(10 * getResources().getDisplayMetrics().density));
        }
        binding.shortcuts.addView(item.getRoot());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
        infoExecutor.shutdownNow();
        importExecutor.shutdownNow();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    /**
     * Se as notificações estiverem bloqueadas, explica para que servem e abre
     * as configurações. Pergunta uma vez só: o app funciona sem elas, mas aí
     * a notificação "Linux ativo" e o botão "Parar tudo" ficam escondidos.
     */
    private void askForNotificationsOnce() {
        if (NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
        if (prefs.getBoolean("asked_notifications", false)) {
            return;
        }
        prefs.edit().putBoolean("asked_notifications", true).apply();
        new AlertDialog.Builder(this)
                .setTitle(R.string.notifications_title)
                .setMessage(R.string.notifications_message)
                .setPositiveButton(R.string.notifications_open, (d, w) -> {
                    Intent intent = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
                    startActivity(intent);
                })
                .setNegativeButton(R.string.notifications_later, null)
                .show();
    }

    /** Primeiro: criar um projeto novo ou trazer um do celular. */
    private void chooseStart() {
        String[] options = {getString(R.string.project_start_new),
                getString(R.string.project_start_folder), getString(R.string.project_start_zip)};
        new AlertDialog.Builder(this)
                .setTitle(R.string.project_start_title)
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        chooseLanguage();
                    } else if (which == 1) {
                        folderPicker.launch(null);
                    } else {
                        zipPicker.launch(new String[]{"application/zip",
                                "application/x-zip-compressed", "application/octet-stream"});
                    }
                })
                .show();
    }

    /** Copia a pasta escolhida para a pasta de projetos, em segundo plano. */
    private void importFolder(Uri tree) {
        if (tree == null) {
            return;
        }
        ImportProgress progress = new ImportProgress(this, R.string.import_project_progress);
        progress.show();
        importExecutor.execute(() -> {
            File dest = null;
            try {
                String name = Importer.projectName(
                        PhoneImport.treeName(getContentResolver(), tree), projectsDir);
                dest = new File(projectsDir, name);
                int n = PhoneImport.copyTree(getContentResolver(), tree, dest, (count, path) -> {
                    if (progress.isCancelled()) {
                        throw new IOException(getString(R.string.import_cancelled));
                    }
                    progress.update(getString(R.string.import_copying, count, path));
                });
                finishImport(progress, dest, n, null);
            } catch (IOException e) {
                if (dest != null) {
                    Projects.delete(dest);
                }
                finishImport(progress, null, 0, e);
            }
        });
    }

    /** Extrai o .zip escolhido numa pasta nova de projeto, em segundo plano. */
    private void importZip(Uri uri) {
        if (uri == null) {
            return;
        }
        ImportProgress progress = new ImportProgress(this, R.string.import_project_progress);
        progress.show();
        importExecutor.execute(() -> {
            File dest = null;
            File tmp = null;
            try {
                String raw = PhoneImport.displayName(getContentResolver(), uri);
                String name = Importer.projectName(raw, projectsDir);
                tmp = File.createTempFile("import", ".zip", getCacheDir());
                PhoneImport.copyUriToFile(getContentResolver(), uri, tmp);
                dest = new File(projectsDir, name);
                int n = Importer.extractZip(tmp, dest, true, (count, path) -> {
                    if (progress.isCancelled()) {
                        throw new IOException(getString(R.string.import_cancelled));
                    }
                    progress.update(getString(R.string.import_copying, count, path));
                });
                finishImport(progress, dest, n, null);
            } catch (IOException e) {
                if (dest != null) {
                    Projects.delete(dest);
                }
                finishImport(progress, null, 0, e);
            } finally {
                if (tmp != null) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            }
        });
    }

    private void finishImport(ImportProgress progress, File project, int files, IOException error) {
        progress.dismiss();
        runOnUiThread(() -> {
            if (isDestroyed()) {
                return;
            }
            if (error != null) {
                Dialogs.error(this, error);
                return;
            }
            refresh();
            android.widget.Toast.makeText(this, getString(R.string.import_project_done,
                    project.getName(), files), android.widget.Toast.LENGTH_LONG).show();
            open(project);
        });
    }

    /** Primeiro a linguagem, depois o nome do projeto. */
    private void chooseLanguage() {
        Language[] all = Language.values();
        List<Gui.Template> templates = Gui.templates();
        String[] labels = new String[all.length + templates.size() + 2];
        for (int i = 0; i < all.length; i++) {
            labels[i] = all[i].label;
        }
        // Depois das linguagens, os modelos que já abrem uma janela.
        for (int i = 0; i < templates.size(); i++) {
            labels[all.length + i] = templates.get(i).label;
        }
        // Por último, o modelo com Maven (baixa bibliotecas de repositórios).
        labels[all.length + templates.size()] = "Java com Maven";
        labels[all.length + templates.size() + 1] = "Spring Boot (web)";
        new AlertDialog.Builder(this)
                .setTitle(R.string.project_language)
                .setItems(labels, (d, which) -> Dialogs.askText(this, R.string.project_new,
                        R.string.project_name_hint, null, name -> {
                            if (which < all.length) {
                                create(name, all[which]);
                            } else if (which == all.length + templates.size()) {
                                createMaven(name);
                            } else if (which == all.length + templates.size() + 1) {
                                createSpringBoot(name);
                            } else {
                                createFromTemplate(name, templates.get(which - all.length));
                            }
                        }))
                .show();
    }

    private void createMaven(String name) {
        try {
            open(Maven.create(projectsDir, name));
        } catch (IOException e) {
            Dialogs.error(this, e);
        }
    }

    private void createSpringBoot(String name) {
        try {
            open(Maven.createSpringBoot(projectsDir, name));
        } catch (IOException e) {
            Dialogs.error(this, e);
        }
    }

    private void createFromTemplate(String name, Gui.Template template) {
        try {
            open(Projects.createWithTemplate(projectsDir, name, template));
        } catch (IOException e) {
            Dialogs.error(this, e);
        }
    }

    private void create(String name, Language lang) {
        try {
            open(Projects.create(projectsDir, name, lang));
        } catch (IOException e) {
            Dialogs.error(this, e);
        }
    }

    /** Clona num projeto novo; se o nome já existir, acrescenta um número. */
    private void clone(String url) {
        String base = Git.projectNameFromUrl(url);
        String name = base;
        for (int i = 2; new File(projectsDir, name).exists(); i++) {
            name = base + "_" + i;
        }
        Intent intent = new Intent(this, GitActivity.class);
        intent.putExtra(GitActivity.EXTRA_CLONE_URL, url.trim());
        intent.putExtra(GitActivity.EXTRA_CLONE_NAME, name);
        startActivity(intent);
    }

    private void open(File project) {
        Intent intent = new Intent(this, EditorActivity.class);
        intent.putExtra(EditorActivity.EXTRA_PROJECT, project.getAbsolutePath());
        startActivity(intent);
    }

    private void confirmDelete(File project) {
        Dialogs.confirm(this, getString(R.string.project_delete_confirm, project.getName()), () -> {
            executor.execute(() -> {
                Projects.delete(project);
                runOnUiThread(() -> {
                    if (!isDestroyed()) {
                        refresh();
                    }
                });
            });
        });
    }

    private void refresh() {
        int generation = ++refreshGeneration;
        List<File> dirs = Projects.list(projectsDir);
        rows.clear();
        for (File d : dirs) {
            rows.add(new Row(d));
        }
        adapter.notifyDataSetChanged();
        binding.empty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        int n = rows.size();
        String count = n == 1 ? getString(R.string.projects_count_one)
                : getString(R.string.projects_count_many, n);
        binding.path.setText(getString(R.string.projects_path, count));

        List<Row> snapshot = new ArrayList<>(rows);
        infoExecutor.execute(() -> {
            for (Row row : snapshot) {
                ProjectInfo info = ProjectInfo.scan(row.dir);
                runOnUiThread(() -> {
                    if (generation != refreshGeneration || isDestroyed()) {
                        return;
                    }
                    row.info = info;
                    int pos = rows.indexOf(row);
                    if (pos >= 0) {
                        adapter.notifyItemChanged(pos);
                    }
                });
            }
        });
    }

    private final class ProjectAdapter extends RecyclerView.Adapter<ProjectAdapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_project, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            Row row = rows.get(position);
            File dir = row.dir;
            ProjectInfo info = row.info;
            h.name.setText(dir.getName());
            Language lang = info != null ? info.language : null;
            int[] colors = info != null ? ProjectInfo.badgeColors(lang)
                    : new int[]{Themes.color(ProjectsActivity.this, R.attr.pdSurface2),
                    Themes.color(ProjectsActivity.this, R.attr.pdMuted)};
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(12 * getResources().getDisplayMetrics().density);
            bg.setColor(colors[0]);
            h.badge.setBackground(bg);
            h.badge.setTextColor(colors[1]);
            h.badge.setText(ProjectInfo.badgeText(lang, dir.getName()));
            h.badge.setTextSize(h.badge.getText().length() > 2 ? 12 : 15);
            h.meta.setText(info != null ? info.describe(System.currentTimeMillis()) : "…");
            if (info != null && info.branch != null) {
                h.branch.setText("⎇ " + info.branch);
                h.branch.setVisibility(View.VISIBLE);
            } else {
                h.branch.setVisibility(View.GONE);
            }
            h.itemView.setOnClickListener(v -> open(dir));
            h.itemView.setOnLongClickListener(v -> {
                confirmDelete(dir);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final TextView badge;
            final TextView name;
            final TextView meta;
            final TextView branch;

            Holder(View v) {
                super(v);
                badge = v.findViewById(R.id.badge);
                name = v.findViewById(R.id.project_item_name);
                meta = v.findViewById(R.id.project_item_meta);
                branch = v.findViewById(R.id.project_item_branch);
            }
        }
    }
}
