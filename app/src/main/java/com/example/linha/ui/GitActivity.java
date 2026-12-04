package com.example.linha.ui;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.linha.R;
import com.example.linha.databinding.ActivityGitBinding;
import com.example.linha.databinding.DialogGitDiffBinding;
import com.example.linha.databinding.ItemGitCommitBinding;
import com.example.linha.databinding.ItemGitFileBinding;
import com.example.linha.linux.ProotEnvironment;
import com.example.linha.project.Git;
import com.example.linha.project.GitDiff;
import com.example.linha.project.GitErrors;
import com.example.linha.project.GitHistory;
import com.example.linha.project.GitSnapshot;
import com.example.linha.project.GitStatus;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Git de um projeto numa tela só: mostra o estado (ramo, GitHub, situação),
 * guia os passos que faltam (iniciar, identidade, conectar), lista as
 * alterações com o diff, salva versões, sincroniza e mostra o histórico.
 * Também faz o clone de um repositório novo (modo clone). Os comandos rodam
 * fora da thread principal; a saída bruta fica em "Detalhes técnicos".
 */
public class GitActivity extends BaseActivity {

    public static final String EXTRA_PROJECT = "project";
    /** Modo clone: URL a clonar e nome da pasta do projeto novo. */
    public static final String EXTRA_CLONE_URL = "clone_url";
    public static final String EXTRA_CLONE_NAME = "clone_name";

    private static final int MAX_DETAILS_CHARS = 30_000;
    /** Intervalo mínimo entre duas consultas ao GitHub (git fetch). */
    private static final long FETCH_INTERVAL_MS = 60_000;

    private interface Result {
        void onResult(int exitCode, List<String> lines);
    }

    private ActivityGitBinding binding;
    private ProotEnvironment linux;
    private File project;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final StringBuilder details = new StringBuilder();
    private final OutputBatcher batcher = new OutputBatcher(this::appendDetailsRaw);

    /** Quantos comandos estão na fila ou rodando (só na thread da tela). */
    private int active;
    private boolean destroyed;
    private boolean refreshing;
    private long lastFetch;

    private GitSnapshot snapshot;
    private boolean cloneInProgress;
    private boolean cloneFailed;
    private boolean cloneDone;

    @Override
    protected boolean usesOwnTopBar() {
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityGitBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        linux = new ProotEnvironment(this);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.cardState.setOnClickListener(v -> {
            if (!cloneInProgress && Git.isRepository(project)) {
                lastFetch = 0;
                refresh(true);
            }
        });
        binding.btnErrorDetails.setOnClickListener(v -> {
            setDetailsOpen(true);
            binding.scroll.post(() -> binding.scroll.fullScroll(View.FOCUS_DOWN));
        });
        binding.detailsHeader.setOnClickListener(v ->
                setDetailsOpen(binding.detailsOutput.getVisibility() != View.VISIBLE));

        binding.btnInit.setOnClickListener(v -> runAction(
                Git.inProject(linuxPath(), Git.init()), R.string.gt_init_done, null));
        binding.btnIdentity.setOnClickListener(v -> saveIdentity(
                binding.identityName.getText().toString(),
                binding.identityEmail.getText().toString()));
        binding.btnRemote.setOnClickListener(v -> connect(
                binding.remoteUrl.getText().toString(),
                binding.remoteUser.getText().toString(),
                binding.remoteToken.getText().toString()));
        binding.btnCommit.setOnClickListener(v -> commit());
        binding.btnPush.setOnClickListener(v -> runAction(
                Git.inProject(linuxPath(), Git.push()), R.string.gt_pushed, null));
        binding.btnPull.setOnClickListener(v -> runAction(
                Git.inProject(linuxPath(), Git.pull()), R.string.gt_pulled, null));
        binding.btnSetIdentity.setOnClickListener(v -> editIdentity());
        binding.btnSetRemote.setOnClickListener(v -> editRemote());
        binding.btnSetToken.setOnClickListener(v -> editToken());
        binding.btnCloneBack.setOnClickListener(v -> finish());

        binding.commitMessage.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                updateControls();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        String cloneUrl = getIntent().getStringExtra(EXTRA_CLONE_URL);
        if (cloneUrl != null) {
            String name = getIntent().getStringExtra(EXTRA_CLONE_NAME);
            project = new File(linux.getProjectsDir(), name);
            if (savedInstanceState == null) {
                startClone(cloneUrl, name);
            } else if (!project.isDirectory()) {
                finish();
                return;
            }
        } else {
            project = new File(getIntent().getStringExtra(EXTRA_PROJECT));
        }
        binding.subtitle.setText(project.getName());
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (project != null && !cloneInProgress && !cloneFailed) {
            refresh(true);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        destroyed = true;
        batcher.discard();
        executor.shutdown();
    }

    private String linuxPath() {
        return linux.toLinuxPath(project);
    }

    // ------------------------------------------------------------ execução

    /**
     * Roda um comando fora da thread da tela. A saída (sem senhas) vai para os
     * detalhes se {@code logDetails}; {@code done} roda na thread da tela.
     */
    private void exec(String command, boolean logDetails, Result done) {
        active++;
        updateControls();
        executor.execute(() -> {
            List<String> lines = new ArrayList<>();
            int code;
            try {
                code = linux.run(command, line -> {
                    lines.add(line);
                    if (logDetails) {
                        batcher.add(GitErrors.redact(line) + "\n");
                    }
                });
            } catch (IOException | InterruptedException | RuntimeException e) {
                String msg = e.getMessage() != null ? e.getMessage() : e.toString();
                lines.add("ERRO: " + msg);
                if (logDetails) {
                    batcher.add(GitErrors.redact("ERRO: " + msg) + "\n");
                }
                code = -1;
            }
            int finalCode = code;
            runOnUiThread(() -> {
                if (destroyed) {
                    return;
                }
                batcher.flush();
                active--;
                updateControls();
                done.onResult(finalCode, lines);
            });
        });
    }

    /** Uma ação do usuário (salvar, enviar...): mostra erro traduzido se falhar e atualiza a tela. */
    private void runAction(String command, int okMessage, Runnable onSuccess) {
        if (active > 0) {
            Toast.makeText(this, R.string.gt_busy, Toast.LENGTH_SHORT).show();
            return;
        }
        clearError();
        appendDetails("");
        exec(command, true, (code, lines) -> {
            if (code == 0) {
                if (okMessage != 0) {
                    Toast.makeText(this, okMessage, Toast.LENGTH_SHORT).show();
                }
                if (onSuccess != null) {
                    onSuccess.run();
                }
            } else {
                showError(code == 124 || code == 143 ? GitErrors.Kind.TIMEOUT
                        : GitErrors.classify(lines));
            }
            refresh(false);
        });
    }

    /** Lê o estado do projeto; se {@code fetch}, depois consulta o GitHub (no máximo 1 vez por minuto). */
    private void refresh(boolean fetch) {
        if (project == null || cloneInProgress) {
            return;
        }
        if (!Git.isRepository(project)) {
            snapshot = null;
            render();
            return;
        }
        if (refreshing) {
            return;
        }
        refreshing = true;
        exec(Git.inProject(linuxPath(), Git.snapshot()), false, (code, lines) -> {
            refreshing = false;
            snapshot = GitSnapshot.parse(lines);
            render();
            long now = System.currentTimeMillis();
            if (fetch && snapshot.hasRemote() && now - lastFetch > FETCH_INTERVAL_MS) {
                lastFetch = now;
                exec(Git.inProject(linuxPath(), Git.fetch()), false, (c, l) -> {
                    if (c == 0) {
                        refresh(false);
                    }
                });
            }
        });
    }

    private void startClone(String url, String name) {
        cloneInProgress = true;
        cloneFailed = false;
        setDetailsOpen(true);
        exec(Git.clone(linux.toLinuxPath(linux.getProjectsDir()), url, name), true, (code, lines) -> {
            cloneInProgress = false;
            if (code == 0 && project.isDirectory()) {
                cloneDone = true;
                appendDetails(getString(R.string.gt_clone_done, name));
                refresh(false);
            } else {
                cloneFailed = true;
                showError(GitErrors.classify(lines));
            }
            render();
        });
    }

    // -------------------------------------------------------------- ações

    private void commit() {
        String message = binding.commitMessage.getText().toString().trim();
        if (message.isEmpty()) {
            return;
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(binding.commitMessage.getWindowToken(), 0);
        }
        // Só apaga a mensagem se o commit deu certo.
        runAction(Git.inProject(linuxPath(), Git.commitAll(message)), R.string.gt_commit_saved,
                () -> binding.commitMessage.setText(""));
    }

    private void saveIdentity(String name, String email) {
        String n = name.trim();
        String e = email.trim();
        if (n.isEmpty() || !e.contains("@") || e.startsWith("@") || e.endsWith("@")) {
            Toast.makeText(this, R.string.gt_identity_invalid, Toast.LENGTH_LONG).show();
            return;
        }
        runAction(Git.setIdentity(n, e), R.string.gt_identity_saved, null);
    }

    /** Guarda o token (se veio), liga o remoto e confere se o GitHub responde. */
    private void connect(String urlText, String user, String token) {
        String url = Git.normalizeRemoteUrl(urlText);
        if (url == null) {
            Toast.makeText(this, R.string.gt_remote_invalid, Toast.LENGTH_LONG).show();
            return;
        }
        String u = user.trim();
        String t = token.trim();
        if (!t.isEmpty() && u.isEmpty()) {
            Toast.makeText(this, R.string.gt_token_need_user, Toast.LENGTH_LONG).show();
            return;
        }
        if (!t.isEmpty()) {
            try {
                Git.saveGitHubToken(linux.getRootfs(), u, t);
            } catch (IOException e) {
                Dialogs.error(this, e);
                return;
            }
            binding.remoteToken.setText("");
        }
        runAction(Git.inProject(linuxPath(), Git.setRemote(url)), 0,
                () -> runAction(Git.inProject(linuxPath(), Git.checkRemote()),
                        R.string.gt_remote_connected, null));
    }

    // ------------------------------------------------------- desenho da tela

    private void render() {
        boolean repo = !cloneInProgress && !cloneFailed && Git.isRepository(project);
        boolean loaded = repo && snapshot != null;
        GitStatus status = loaded ? snapshot.status : null;

        // Cartão de estado
        binding.btnCloneBack.setVisibility(cloneFailed || cloneDone ? View.VISIBLE : View.GONE);
        if (cloneInProgress) {
            binding.stateBranch.setText(R.string.gt_no_repo_state);
            binding.stateRemote.setVisibility(View.GONE);
            binding.stateSituation.setText(getString(R.string.gt_cloning, project.getName()));
            binding.stateExtra.setVisibility(View.GONE);
        } else if (cloneFailed) {
            binding.stateBranch.setText(R.string.gt_no_repo_state);
            binding.stateRemote.setVisibility(View.GONE);
            binding.stateSituation.setText(R.string.gt_clone_failed);
            binding.stateExtra.setVisibility(View.GONE);
        } else if (!repo) {
            binding.stateBranch.setText(R.string.gt_no_repo_state);
            binding.stateRemote.setVisibility(View.GONE);
            binding.stateSituation.setText(R.string.gt_sit_no_git);
            binding.stateExtra.setVisibility(View.GONE);
        } else if (!loaded) {
            binding.stateBranch.setText("…");
            binding.stateRemote.setVisibility(View.GONE);
            binding.stateSituation.setText(R.string.gt_loading);
            binding.stateExtra.setVisibility(View.GONE);
        } else {
            binding.stateBranch.setText(status.detached ? getString(R.string.gt_branch_detached)
                    : status.branch.isEmpty() ? getString(R.string.gt_branch_none) : status.branch);
            String pretty = GitStatus.prettyRemote(snapshot.remote);
            binding.stateRemote.setVisibility(View.VISIBLE);
            binding.stateRemote.setText(pretty == null ? getString(R.string.gt_remote_none)
                    : getString(R.string.gt_remote_to, pretty));
            showSituation(status);
        }

        // Passos
        binding.cardInit.setVisibility(!repo && !cloneInProgress && !cloneFailed
                ? View.VISIBLE : View.GONE);
        binding.cardIdentity.setVisibility(loaded && !snapshot.hasIdentity() ? View.VISIBLE : View.GONE);
        boolean needRemote = loaded && !snapshot.hasRemote();
        binding.cardRemote.setVisibility(needRemote ? View.VISIBLE : View.GONE);
        if (needRemote) {
            boolean hasToken = Git.hasGitHubToken(linux.getRootfs());
            int fields = hasToken ? View.GONE : View.VISIBLE;
            binding.remoteTokenWhat.setVisibility(fields);
            binding.remoteUser.setVisibility(fields);
            binding.remoteToken.setVisibility(fields);
            binding.remoteTokenSaved.setVisibility(hasToken ? View.VISIBLE : View.GONE);
        }

        // Seções
        binding.groupRepo.setVisibility(loaded ? View.VISIBLE : View.GONE);
        if (loaded) {
            fillChanges(status);
            fillHistory();
            fillSettings();
        }
        updateControls();
    }

    private void showSituation(GitStatus st) {
        List<String> parts = new ArrayList<>();
        int conflicts = st.conflictCount();
        int changed = st.changes.size() - conflicts;
        if (conflicts > 0) {
            parts.add(getResources().getQuantityString(R.plurals.gt_conflict_files, conflicts, conflicts));
        }
        if (changed > 0) {
            parts.add(getResources().getQuantityString(R.plurals.gt_changed_files, changed, changed));
        }
        if (st.ahead > 0) {
            parts.add(getResources().getQuantityString(R.plurals.gt_to_send, st.ahead, st.ahead));
        }
        if (st.behind > 0) {
            parts.add(getResources().getQuantityString(R.plurals.gt_to_pull, st.behind, st.behind));
        }
        boolean neverSent = snapshot.hasRemote() && st.hasCommits && st.ahead == 0
                && (st.upstream == null || st.upstreamGone);
        if (neverSent) {
            parts.add(getString(R.string.gt_sit_never_sent));
        }
        String primary;
        if (!parts.isEmpty()) {
            primary = parts.remove(0);
        } else if (!st.hasCommits) {
            primary = getString(R.string.gt_sit_no_commits);
        } else if (!snapshot.hasRemote()) {
            primary = getString(R.string.gt_sit_clean_local);
        } else {
            primary = getString(R.string.gt_sit_clean_sent);
        }
        binding.stateSituation.setText(primary);
        if (parts.isEmpty()) {
            binding.stateExtra.setVisibility(View.GONE);
        } else {
            binding.stateExtra.setVisibility(View.VISIBLE);
            binding.stateExtra.setText(String.join(" · ", parts));
        }
    }

    private void fillChanges(GitStatus status) {
        LinearLayout list = binding.changesList;
        list.removeAllViews();
        binding.changesEmpty.setVisibility(status.changes.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (GitStatus.Change change : status.changes) {
            ItemGitFileBinding row = ItemGitFileBinding.inflate(inflater, list, false);
            int color;
            int label;
            switch (change.kind) {
                case NEW:
                    color = Themes.color(this, R.attr.pdOk);
                    label = R.string.gt_badge_new;
                    break;
                case DELETED:
                    color = Themes.color(this, R.attr.pdError);
                    label = R.string.gt_badge_deleted;
                    break;
                case RENAMED:
                    color = Themes.color(this, R.attr.pdMuted);
                    label = R.string.gt_badge_renamed;
                    break;
                case CONFLICT:
                    color = Themes.color(this, R.attr.pdError);
                    label = R.string.gt_badge_conflict;
                    break;
                default:
                    color = Themes.color(this, R.attr.pdAccentLight);
                    label = R.string.gt_badge_modified;
            }
            row.fileBadge.setText(label);
            row.fileBadge.setTextColor(color);
            row.fileBadge.setBackgroundTintList(ColorStateList.valueOf(withAlpha(color, 0x2E)));
            row.filePath.setText(change.path);
            if (change.oldPath != null) {
                row.fileOld.setVisibility(View.VISIBLE);
                row.fileOld.setText(getString(R.string.gt_renamed_from, change.oldPath));
            }
            row.getRoot().setOnClickListener(v -> showDiff(change));
            list.addView(row.getRoot());
        }
    }

    private void fillHistory() {
        LinearLayout list = binding.historyList;
        list.removeAllViews();
        binding.historyEmpty.setVisibility(snapshot.history.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        long now = System.currentTimeMillis() / 1000;
        for (GitHistory.Entry e : snapshot.history) {
            ItemGitCommitBinding row = ItemGitCommitBinding.inflate(inflater, list, false);
            row.commitHash.setText(e.hash);
            row.commitMessage.setText(e.message);
            row.commitMeta.setText(e.author + " · " + GitHistory.relative(now, e.timeSeconds));
            list.addView(row.getRoot());
        }
    }

    private void fillSettings() {
        binding.setIdentityValue.setText(snapshot.hasIdentity()
                ? snapshot.name + " <" + snapshot.email + ">" : getString(R.string.gt_not_set));
        String pretty = GitStatus.prettyRemote(snapshot.remote);
        binding.setRemoteValue.setText(pretty == null ? getString(R.string.gt_not_set) : pretty);
        binding.setTokenValue.setText(Git.hasGitHubToken(linux.getRootfs())
                ? R.string.gt_set_token_saved : R.string.gt_set_token_none);
    }

    /** Liga/desliga botões conforme o estado e se há algo rodando. */
    private void updateControls() {
        boolean busy = active > 0;
        binding.progress.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
        if (busy) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        boolean loaded = snapshot != null;
        boolean identity = loaded && snapshot.hasIdentity();
        boolean remote = loaded && snapshot.hasRemote();
        GitStatus st = loaded ? snapshot.status : GitStatus.empty();

        binding.btnInit.setEnabled(!busy);
        binding.btnIdentity.setEnabled(!busy);
        binding.btnRemote.setEnabled(!busy);
        binding.btnSetIdentity.setEnabled(!busy);
        binding.btnSetRemote.setEnabled(!busy);
        binding.btnSetToken.setEnabled(!busy);

        boolean hasMessage = !binding.commitMessage.getText().toString().trim().isEmpty();
        binding.btnCommit.setEnabled(!busy && identity && hasMessage && !st.changes.isEmpty());
        binding.commitHint.setVisibility(loaded && !identity ? View.VISIBLE : View.GONE);

        binding.btnPush.setEnabled(!busy && remote && st.hasCommits);
        binding.btnPull.setEnabled(!busy && remote);
        binding.btnPush.setText(st.ahead > 0
                ? getString(R.string.gt_push_button_n, st.ahead) : getString(R.string.gt_push_button));
        binding.btnPull.setText(st.behind > 0
                ? getString(R.string.gt_pull_button_n, st.behind) : getString(R.string.gt_pull_button));
        if (!remote) {
            binding.syncHint.setText(R.string.gt_sync_no_remote);
        } else if (!st.hasCommits) {
            binding.syncHint.setText(R.string.gt_sync_no_commits);
        } else {
            binding.syncHint.setText(R.string.gt_sync_hint);
        }
    }

    // ---------------------------------------------------------------- erros

    private void clearError() {
        binding.cardError.setVisibility(View.GONE);
    }

    private void showError(GitErrors.Kind kind) {
        int title;
        int text;
        switch (kind) {
            case AUTH:
                title = R.string.gt_err_auth_title;
                text = R.string.gt_err_auth_text;
                break;
            case NON_FAST_FORWARD:
                title = R.string.gt_err_nff_title;
                text = R.string.gt_err_nff_text;
                break;
            case REPO_NOT_FOUND:
                title = R.string.gt_err_notfound_title;
                text = R.string.gt_err_notfound_text;
                break;
            case NO_NETWORK:
                title = R.string.gt_err_network_title;
                text = R.string.gt_err_network_text;
                break;
            case TIMEOUT:
                title = R.string.gt_err_timeout_title;
                text = R.string.gt_err_timeout_text;
                break;
            case CONFLICT:
                title = R.string.gt_err_conflict_title;
                text = R.string.gt_err_conflict_text;
                break;
            case LOCAL_CHANGES:
                title = R.string.gt_err_local_title;
                text = R.string.gt_err_local_text;
                break;
            case NO_REMOTE_BRANCH:
                title = R.string.gt_err_noremote_title;
                text = R.string.gt_err_noremote_text;
                break;
            case NO_COMMITS:
                title = R.string.gt_err_nocommits_title;
                text = R.string.gt_err_nocommits_text;
                break;
            case NO_IDENTITY:
                title = R.string.gt_err_identity_title;
                text = R.string.gt_err_identity_text;
                break;
            case NOTHING_TO_COMMIT:
                title = R.string.gt_err_nothing_title;
                text = R.string.gt_err_nothing_text;
                break;
            default:
                title = R.string.gt_err_other_title;
                text = R.string.gt_err_other_text;
        }
        binding.errorTitle.setText(title);
        binding.errorTitle.setTextColor(Themes.color(this, R.attr.pdError));
        binding.errorText.setText(text);
        binding.cardError.setVisibility(View.VISIBLE);
        binding.scroll.post(() -> binding.scroll.smoothScrollTo(0, 0));
    }

    // ------------------------------------------------------------- detalhes

    private void setDetailsOpen(boolean open) {
        binding.detailsOutput.setVisibility(open ? View.VISIBLE : View.GONE);
        binding.detailsChevron.setImageResource(open ? R.drawable.ic_chevron_up : R.drawable.ic_chevron_down);
    }

    private void appendDetails(String line) {
        batcher.flush();
        appendDetailsRaw(line + "\n");
    }

    private void appendDetailsRaw(String text) {
        details.append(text);
        if (details.length() > MAX_DETAILS_CHARS) {
            details.delete(0, details.length() - MAX_DETAILS_CHARS);
        }
        binding.detailsOutput.setText(details);
    }

    // ----------------------------------------------------------------- diff

    private void showDiff(GitStatus.Change change) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        DialogGitDiffBinding d = DialogGitDiffBinding.inflate(getLayoutInflater());
        d.diffTitle.setText(change.path);
        d.diffText.setText(R.string.gt_diff_loading);
        d.diffText.setPadding(dp(16), dp(12), dp(16), dp(24));
        d.diffClose.setOnClickListener(v -> dialog.dismiss());
        int height = Math.round(getResources().getDisplayMetrics().heightPixels * 0.8f);
        d.getRoot().setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height));
        dialog.setContentView(d.getRoot());
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.show();

        String command = change.kind == GitStatus.Kind.NEW
                ? Git.diffNewFile(change.path)
                : Git.diffFile(change.path, change.oldPath);
        exec(Git.inProject(linuxPath(), command), false, (code, lines) -> {
            List<String> clean = new ArrayList<>();
            for (String l : lines) {
                clean.add(GitErrors.redact(l));
            }
            d.diffText.setText(renderDiff(GitDiff.parse(clean)));
        });
    }

    private CharSequence renderDiff(List<GitDiff.Line> lines) {
        if (lines.isEmpty()) {
            return getString(R.string.gt_diff_empty);
        }
        int ok = Themes.color(this, R.attr.pdOk);
        int error = Themes.color(this, R.attr.pdError);
        int accent = Themes.color(this, R.attr.pdAccentLight);
        int text = Themes.color(this, R.attr.pdText);
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (GitDiff.Line line : lines) {
            int start = sb.length();
            sb.append(line.text.isEmpty() ? " " : line.text).append('\n');
            int fg;
            switch (line.type) {
                case ADDED:
                    fg = ok;
                    sb.setSpan(new BackgroundColorSpan(withAlpha(ok, 0x26)), start, sb.length() - 1,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case REMOVED:
                    fg = error;
                    sb.setSpan(new BackgroundColorSpan(withAlpha(error, 0x26)), start, sb.length() - 1,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case HUNK:
                    fg = accent;
                    break;
                default:
                    fg = text;
            }
            sb.setSpan(new ForegroundColorSpan(fg), start, sb.length() - 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    // ---------------------------------------------------------------- ajustes

    private void editIdentity() {
        EditText name = field(R.string.gt_identity_name, InputType.TYPE_TEXT_VARIATION_PERSON_NAME);
        EditText email = field(R.string.gt_identity_email, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        if (snapshot != null) {
            name.setText(snapshot.name);
            email.setText(snapshot.email);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.gt_identity_title)
                .setView(column(name, email))
                .setPositiveButton(R.string.gt_ok, (dlg, w) ->
                        saveIdentity(name.getText().toString(), email.getText().toString()))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void editRemote() {
        String current = snapshot != null ? snapshot.remote : "";
        Dialogs.askText(this, R.string.gt_set_remote, R.string.gt_remote_url_hint,
                current.isEmpty() ? null : current, url -> connect(url, "", ""));
    }

    /** Usuário e token do GitHub, para push e pull de repositórios privados. */
    private void editToken() {
        File rootfs = linux.getRootfs();
        EditText user = field(R.string.gt_token_user_hint, InputType.TYPE_TEXT_VARIATION_NORMAL);
        EditText token = field(R.string.gt_token_hint, InputType.TYPE_TEXT_VARIATION_PASSWORD);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(R.string.gt_set_token)
                .setMessage(R.string.gt_token_what)
                .setView(column(user, token))
                .setPositiveButton(R.string.gt_ok, (dlg, w) -> {
                    String u = user.getText().toString().trim();
                    String t = token.getText().toString().trim();
                    if (u.isEmpty() || t.isEmpty()) {
                        Toast.makeText(this, R.string.gt_token_need_user, Toast.LENGTH_LONG).show();
                        return;
                    }
                    try {
                        Git.saveGitHubToken(rootfs, u, t);
                        Toast.makeText(this, R.string.gt_set_token_saved, Toast.LENGTH_SHORT).show();
                        render();
                    } catch (IOException e) {
                        Dialogs.error(this, e);
                    }
                })
                .setNegativeButton(R.string.cancel, null);
        if (Git.hasGitHubToken(rootfs)) {
            builder.setNeutralButton(R.string.gt_set_token_remove, (dlg, w) -> {
                Git.removeGitHubToken(rootfs);
                Toast.makeText(this, R.string.gt_set_token_removed, Toast.LENGTH_SHORT).show();
                render();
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
        int pad = dp(20);
        box.setPadding(pad, pad / 2, pad, 0);
        for (View v : views) {
            box.addView(v);
        }
        return box;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }
}
