package com.example.linha.ui;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/** Base de todas as telas: aplica o tema escolhido e o reaplica se ele mudar. */
public abstract class BaseActivity extends AppCompatActivity {

    private String themeId;

    /** Telas com barra própria (sem a barra do Android) devolvem true. */
    protected boolean usesOwnTopBar() {
        return false;
    }

    /** Telas que não podem ser recriadas agora (ex.: programa rodando) devolvem false. */
    protected boolean canRecreateForTheme() {
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        themeId = Themes.current(this);
        setTheme(Themes.style(themeId, usesOwnTopBar()));
        super.onCreate(savedInstanceState);
    }

    /** O tema gravado já não é o desta tela (mudou nas Configurações). */
    protected final boolean themeStale() {
        return !Themes.current(this).equals(themeId);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!Themes.current(this).equals(themeId) && canRecreateForTheme()) {
            recreate();
        }
    }
}
