package com.example.linha.ui;

import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.example.linha.R;
import com.example.linha.databinding.ActivityGitBinding;
import com.example.linha.linux.ProotEnvironment;
import com.example.linha.project.Git;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Git de um projeto: iniciar repositório, commit, histórico, remoto, push e
 * pull. Também faz o clone de um repositório novo (modo clone).
 */
public class GitActivity extends BaseActivity {

    public static final String EXTRA_PROJECT = "project";
    /** Modo clone: URL a clonar e nome da pasta do projeto novo. */
    public static final String EXTRA_CLONE_URL = "clone_url";
    public static final String EXTRA_CLONE_NAME = "clone_name";

    private static final int MAX_OUTPUT_CHARS = 100_000;

    private ActivityGitBinding binding;
    private ProotEnvironment linux;
    private File project;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final StringBuilder output = new StringBuilder();
    private boolean busy;
    /** Agrupa as linhas de saída: a tela atualiza no máximo a cada 50 ms. */
    private final OutputBatcher batcher = new OutputBatcher(this::appendRaw);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityGitBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        linux = new ProotEnvironment(this);

        binding.btnInit.setOnClickListener(v -> runGit(Git.init(), true));
        binding.btnStatus.setOnClickListener(v -> runGit(Git.status(), false));
        binding.btnLog.setOnClickListener(v -> runGit(Git.log(), false));
        binding.btnCommit.setOnClickListener(v -> commit());
        binding.btnRemote.setOnClickListener(v -> Dialogs.askText(this, R.string.git_remote,
                R.string.git_remote_hint, null, url -> runGit(Git.setRemote(url), false)));
        binding.btnPush.setOnClickListener(v -> runGit(Git.push(), false));
        binding.btnPull.setOnClickListener(v -> runGit(Git.pull(), true));

        String cloneUrl = getIntent().getStringExtra(EXTRA_CLONE_URL);
        if (cloneUrl != null) {
            String name = getIntent().getStringExtra(EXTRA_CLONE_NAME);
            project = new File(linux.getProjectsDir(), name);
            setTitle(getString(R.string.git_clone_title, name));
            if (savedInstanceState == null) {
                startClone(cloneUrl, name);
            }
        } else {
            project = new File(getIntent().getStringExtra(EXTRA_PROJECT));
            setTitle(getString(R.string.git_title, project.getName()));
            refreshState();
            if (Git.isRepository(project)) {
                runGit(Git.status(), false);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        batcher.discard();
        executor.shutdown();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.git, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        for (int i = 0; i < menu.size(); i++) {
            menu.getItem(i).setEnabled(!busy);
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_identity) {
            editIdentity();
            return true;
        } else if (item.getItemId() == R.id.action_token) {
            editToken();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ------------------------------------------------------------ comandos

    private void commit() {
        String message = binding.commitMessage.getText().toString().trim();
        if (message.isEmpty()) {
            binding.commitMessage.setError(getString(R.string.git_commit_empty));
            return;
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(binding.commitMessage.getWindowToken(), 0);
        }
        // Só apaga a mensagem se o commit deu certo.
        runGit(Git.commitAll(message), false, code -> {
            if (code == 0) {
                binding.commitMessage.setText("");
            }
        });
    }

    private void startClone(String url, String name) {
        binding.btnInit.setVisibility(View.GONE);
        binding.repoActions.setVisibility(View.GONE);
        binding.gitState.setText(getString(R.string.git_cloning, url));
        run(Git.clone(linux.toLinuxPath(linux.getProjectsDir()), url, name), code -> {
            if (code == 0 && project.isDirectory()) {
                appendOutput(getString(R.string.git_clone_done, name));
                setTitle(getString(R.string.git_title, name));
                refreshState();
            } else {
                binding.gitState.setText(R.string.git_clone_failed);
            }
        });
    }

    /** Roda um comando git na pasta do projeto. */
    private void runGit(String command, boolean refreshAfter) {
        runGit(command, refreshAfter, code -> { });
    }

    private void runGit(String command, boolean refreshAfter, Done extra) {
        run(Git.inProject(linux.toLinuxPath(project), command), code -> {
            if (refreshAfter) {
                refreshState();
            }
            extra.onDone(code);
        });
    }

    private interface Done {
        void onDone(int exitCode);
    }

    private void run(String command, Done done) {
        if (busy) {
            Toast.makeText(this, R.string.git_busy, Toast.LENGTH_SHORT).show();
            return;
        }
        setBusy(true);
        appendOutput("");
        executor.execute(() -> {
            int code;
            try {
                code = linux.run(command, line -> batcher.add(line + "\n"));
            } catch (IOException | InterruptedException | RuntimeException e) {
                String msg = e.getMessage() != null ? e.getMessage() : e.toString();
                batcher.add("ERRO: " + msg + "\n");
                code = -1;
            }
            int finalCode = code;
            runOnUiThread(() -> {
                batcher.flush();
                setBusy(false);
                done.onDone(finalCode);
            });
        });
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        binding.progress.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
        if (busy) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        List<View> buttons = new ArrayList<>();
        buttons.add(binding.btnInit);
        buttons.add(binding.btnCommit);
        buttons.add(binding.btnStatus);
        buttons.add(binding.btnLog);
        buttons.add(binding.btnRemote);
        buttons.add(binding.btnPull);
        buttons.add(binding.btnPush);
        for (View b : buttons) {
            b.setEnabled(!busy);
        }
        invalidateOptionsMenu();
    }

    private void refreshState() {
        boolean repo = Git.isRepository(project);
        binding.btnInit.setVisibility(repo ? View.GONE : View.VISIBLE);
        binding.repoActions.setVisibility(repo ? View.VISIBLE : View.GONE);
        binding.gitState.setText(repo ? R.string.git_state_repo : R.string.git_state_no_repo);
    }

    private void appendOutput(String line) {
        batcher.flush();
        appendRaw(line + "\n");
    }

    private void appendRaw(String text) {
        output.append(text);
        if (output.length() > MAX_OUTPUT_CHARS) {
            output.delete(0, output.length() - MAX_OUTPUT_CHARS);
        }
        binding.output.setText(output);
        Scrolls.scrollToBottom(binding.outputScroll);
    }

    // --------------------------------------------------------- configuração

    /** Nome e e-mail que aparecem nos commits. */
    private void editIdentity() {
        EditText name = field(R.string.git_identity_name, InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
        EditText email = field(R.string.git_identity_email, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        new AlertDialog.Builder(this)
                .setTitle(R.string.git_identity)
                .setView(column(name, email))
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String n = name.getText().toString().trim();
                    String e = email.getText().toString().trim();
                    if (!n.isEmpty() && !e.isEmpty()) {
                        run(Git.setIdentity(n, e), code -> { });
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        // Preenche com o que já estiver configurado.
        executor.execute(() -> {
            List<String> lines = new ArrayList<>();
            try {
                linux.run(Git.readIdentity(), lines::add);
            } catch (IOException | InterruptedException | RuntimeException ignored) {
                return;
            }
            String[] identity = Git.parseIdentity(lines);
            runOnUiThread(() -> {
                if (!identity[0].isEmpty() && name.getText().length() == 0) {
                    name.setText(identity[0]);
                }
                if (!identity[1].isEmpty() && email.getText().length() == 0) {
                    email.setText(identity[1]);
                }
            });
        });
    }

    /** Usuário e token do GitHub, para push e pull de repositórios privados. */
    private void editToken() {
        File rootfs = linux.getRootfs();
        EditText user = field(R.string.git_token_user, InputType.TYPE_TEXT_VARIATION_NORMAL);
        EditText token = field(R.string.git_token_value, InputType.TYPE_TEXT_VARIATION_PASSWORD);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(R.string.git_token)
                .setMessage(R.string.git_token_help)
                .setView(column(user, token))
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String u = user.getText().toString().trim();
                    String t = token.getText().toString().trim();
                    if (u.isEmpty() || t.isEmpty()) {
                        return;
                    }
                    try {
                        Git.saveGitHubToken(rootfs, u, t);
                        appendOutput(getString(R.string.git_token_saved));
                    } catch (IOException e) {
                        Dialogs.error(this, e);
                    }
                })
                .setNegativeButton(R.string.cancel, null);
        if (Git.hasGitHubToken(rootfs)) {
            builder.setNeutralButton(R.string.git_token_remove, (d, w) -> {
                Git.removeGitHubToken(rootfs);
                appendOutput(getString(R.string.git_token_removed));
            });
        }
        builder.show();
    }

    private EditText field(int hint, int variation) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | variation);
        return e;
    }

    private View column(View... views) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        for (View v : views) {
            box.addView(v);
        }
        return box;
    }
}
