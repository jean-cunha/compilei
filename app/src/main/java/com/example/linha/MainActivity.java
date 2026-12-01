package com.example.linha;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;


import com.example.linha.ui.BaseActivity;
import com.example.linha.ui.Brand;

import com.example.linha.databinding.ActivityMainBinding;
import com.example.linha.linux.ProotEnvironment;
import com.example.linha.ui.ProjectsActivity;
import com.example.linha.ui.Scrolls;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Primeira tela: prepara o ambiente Linux (Alpine + JDK) e depois abre a
 * lista de projetos. Se o ambiente já estiver pronto, vai direto.
 */
public class MainActivity extends BaseActivity {

    private static final int MAX_LOG_CHARS = 100_000;

    private ActivityMainBinding binding;
    private ProotEnvironment linux;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final StringBuilder log = new StringBuilder();
    /** A instalação está rodando: o tema não pode mudar (recriar a tela perderia o andamento). */
    private boolean installing;

    @Override
    protected boolean usesOwnTopBar() {
        return true;
    }

    @Override
    protected boolean canRecreateForTheme() {
        return !installing;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        linux = new ProotEnvironment(this);
        if (linux.isInstalled() && linux.isJdkInstalled()) {
            openProjects();
            return;
        }

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.btnSetup.setOnClickListener(v -> setUp());

        binding.brand.setText(Brand.wordmark(this));
        // Passo 1: tocar num tema grava e recria a tela (o passo 2 ainda não começou).
        binding.themePicker.setListener(id -> recreate());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }

    private void setUp() {
        installing = true;
        binding.themePicker.setLocked(true);
        binding.logScroll.setVisibility(View.VISIBLE);
        binding.btnSetup.setEnabled(false);
        binding.progress.setVisibility(View.VISIBLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        executor.execute(() -> {
            String error = null;
            try {
                linux.setUp(line -> runOnUiThread(() -> appendLog(line)));
            } catch (Exception e) {
                error = e.getMessage() != null ? e.getMessage() : e.toString();
            }
            String finalError = error;
            runOnUiThread(() -> {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                binding.progress.setVisibility(View.GONE);
                installing = false;
                if (finalError == null) {
                    openProjects();
                } else {
                    appendLog("ERRO: " + finalError);
                    appendLog("Confira a internet e tente de novo.");
                    binding.btnSetup.setText(R.string.setup_retry);
                    binding.btnSetup.setEnabled(true);
                    binding.themePicker.setLocked(false);
                }
            });
        });
    }

    private void openProjects() {
        startActivity(new Intent(this, ProjectsActivity.class));
        finish();
    }

    private void appendLog(String line) {
        log.append(line).append('\n');
        if (log.length() > MAX_LOG_CHARS) {
            log.delete(0, log.length() - MAX_LOG_CHARS);
        }
        binding.log.setText(log);
        Scrolls.scrollToBottom(binding.logScroll);
    }
}
