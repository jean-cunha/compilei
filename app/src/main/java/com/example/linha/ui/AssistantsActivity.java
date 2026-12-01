package com.example.linha.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.linha.R;
import com.example.linha.linux.ProotEnvironment;
import com.example.linha.project.Assistants;
import com.example.linha.project.Assistants.Assistant;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/**
 * Lista os assistentes de IA (Claude Code, Gemini CLI, Codex e OpenCode). Instalar,
 * abrir e remover rodam no terminal; aqui só se escolhe o que fazer (decisão 027).
 */
public class AssistantsActivity extends BaseActivity {

    /** Pasta do projeto (caminho do Android); opcional. */
    public static final String EXTRA_PROJECT = "project";

    private static final String TIP_BACK = "; echo; echo '> Toque em Voltar para continuar.'";

    private ProotEnvironment linux;
    private String linuxProject = ProotEnvironment.PROJECTS_IN_LINUX;
    private final Map<Assistant, View> cards = new EnumMap<>(Assistant.class);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_assistants);
        setTitle(R.string.ai_title);

        linux = new ProotEnvironment(this);
        Assistants.migrateLegacy(linux.getRootfs());

        TextView projectText = findViewById(R.id.ai_project);
        String project = getIntent().getStringExtra(EXTRA_PROJECT);
        if (project != null) {
            File f = new File(project);
            try {
                linuxProject = linux.toLinuxPath(f);
                projectText.setText(getString(R.string.ai_project, f.getName()));
            } catch (IllegalArgumentException e) {
                projectText.setVisibility(View.GONE);
            }
        } else {
            projectText.setVisibility(View.GONE);
        }

        LinearLayout list = findViewById(R.id.ai_list);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (Assistant a : Assistant.values()) {
            View card = inflater.inflate(R.layout.item_assistant, list, false);
            bindStatic(card, a);
            list.addView(card);
            cards.put(a, card);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        File rootfs = linux.getRootfs();
        for (Assistant a : Assistant.values()) {
            View card = cards.get(a);
            boolean installed = Assistants.isInstalled(rootfs, a);
            ((TextView) card.findViewById(R.id.ai_state)).setText(
                    installed ? R.string.ai_installed : R.string.ai_not_installed);
            card.findViewById(R.id.ai_install).setVisibility(installed ? View.GONE : View.VISIBLE);
            card.findViewById(R.id.ai_open).setVisibility(installed ? View.VISIBLE : View.GONE);
            card.findViewById(R.id.ai_remove).setVisibility(installed ? View.VISIBLE : View.GONE);
        }
    }

    private void bindStatic(View card, Assistant a) {
        ImageView icon = card.findViewById(R.id.ai_icon);
        if (a == Assistant.CLAUDE) {
            icon.setImageResource(R.drawable.ic_claude);
        } else {
            icon.setImageResource(R.drawable.ic_ai);
            icon.setColorFilter(Themes.color(this, R.attr.pdAccent));
        }
        ((TextView) card.findViewById(R.id.ai_name)).setText(Assistants.label(a));
        ((TextView) card.findViewById(R.id.ai_desc)).setText(description(a));
        ((TextView) card.findViewById(R.id.ai_size)).setText(
                a == Assistant.CLAUDE ? R.string.ai_size_claude : R.string.ai_size_node);

        ((Button) card.findViewById(R.id.ai_install)).setOnClickListener(v -> install(a));
        ((Button) card.findViewById(R.id.ai_open)).setOnClickListener(v -> open(a));
        ((Button) card.findViewById(R.id.ai_remove)).setOnClickListener(v -> confirmRemove(a));
        ImageButton key = card.findViewById(R.id.ai_key);
        if (Assistants.keyVariable(a) == null) {
            key.setVisibility(View.GONE);
        } else {
            key.setOnClickListener(v -> editKey(a));
        }
    }

    private static int description(Assistant a) {
        switch (a) {
            case CLAUDE:
                return R.string.ai_desc_claude;
            case GEMINI:
                return R.string.ai_desc_gemini;
            case CODEX:
                return R.string.ai_desc_codex;
            default:
                return R.string.ai_desc_opencode;
        }
    }

    private void install(Assistant a) {
        String arch;
        try {
            arch = ProotEnvironment.alpineArch();
        } catch (IOException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        launch("install:" + Assistants.id(a), Assistants.label(a),
                Assistants.installCommand(a, arch) + TIP_BACK);
    }

    private void open(Assistant a) {
        // Sessão viva do mesmo assistente e projeto: só religa.
        launch("ai:" + Assistants.id(a) + ":" + linuxProject, Assistants.label(a),
                Assistants.openCommand(a, linuxProject));
    }

    private void confirmRemove(Assistant a) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.ai_remove_confirm, Assistants.label(a)))
                .setPositiveButton(R.string.ai_remove, (d, w) ->
                        launch("install:" + Assistants.id(a), Assistants.label(a),
                                Assistants.removeCommand(a) + TIP_BACK))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** Abre o terminal com a sessão; uma sessão já encerrada com a mesma chave é descartada. */
    private void launch(String key, String title, String command) {
        TerminalSessions sessions = TerminalSessions.get();
        TerminalSessions.Entry old = sessions.find(key);
        if (old != null && old.finished) {
            sessions.close(old);
        }
        Intent intent = new Intent(this, TerminalActivity.class);
        intent.putExtra(TerminalActivity.EXTRA_KEY, key);
        intent.putExtra(TerminalActivity.EXTRA_COMMAND, command);
        intent.putExtra(TerminalActivity.EXTRA_TITLE, title);
        startActivity(intent);
    }

    private void editKey(Assistant a) {
        File rootfs = linux.getRootfs();
        String variable = Assistants.keyVariable(a);
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(variable);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(R.string.ai_key)
                .setMessage(getString(R.string.ai_key_help, variable))
                .setView(input)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String value = input.getText().toString().trim();
                    if (value.isEmpty()) {
                        return;
                    }
                    try {
                        Assistants.saveKey(rootfs, a, value);
                        Toast.makeText(this, R.string.ai_key_saved, Toast.LENGTH_SHORT).show();
                    } catch (IOException e) {
                        Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null);
        if (Assistants.hasKey(rootfs, a)) {
            b.setNeutralButton(R.string.delete, (d, w) -> {
                try {
                    Assistants.removeKey(rootfs, a);
                    Toast.makeText(this, R.string.ai_key_removed, Toast.LENGTH_SHORT).show();
                } catch (IOException e) {
                    Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }
        b.show();
    }
}
