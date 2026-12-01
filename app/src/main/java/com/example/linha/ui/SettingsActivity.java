package com.example.linha.ui;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;

import com.example.linha.R;
import com.example.linha.Settings;
import com.example.linha.databinding.ActivitySettingsBinding;

/** Configurações: aparência, editor, programas, tela virtual e sobre. */
public class SettingsActivity extends BaseActivity {

    private static final int MEMORY_STEP_MB = 32;

    private ActivitySettingsBinding binding;

    @Override
    protected boolean usesOwnTopBar() {
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setTitle(R.string.settings_title);
        binding.btnBack.setOnClickListener(v -> finish());

        // Tema: grava, e a própria BaseActivity recria no onResume; aqui recria já.
        binding.themePicker.setListener(id -> recreate());

        // Editor
        int font = Settings.getFontSp(this);
        binding.fontSlider.setValueFrom(Settings.MIN_FONT_SP);
        binding.fontSlider.setValueTo(Settings.MAX_FONT_SP);
        binding.fontSlider.setStepSize(1);
        binding.fontSlider.setValue(font);
        showFont(font);
        binding.fontSlider.addOnChangeListener((slider, value, fromUser) -> {
            int sp = Math.round(value);
            Settings.setFontSp(this, sp);
            showFont(sp);
        });

        // Programas
        binding.memorySlider.setValueFrom(Settings.MIN_MEMORY_MB);
        binding.memorySlider.setValueTo(Settings.MAX_MEMORY_MB);
        binding.memorySlider.setStepSize(MEMORY_STEP_MB);
        binding.memorySlider.setValue(snapMemory(Settings.getMaxMemoryMb(this)));
        showMemory(Settings.getMaxMemoryMb(this));
        binding.memorySlider.addOnChangeListener((slider, value, fromUser) -> {
            int mb = Math.round(value);
            Settings.setMaxMemoryMb(this, mb);
            showMemory(mb);
        });
        binding.memoryHint.setText(getString(R.string.settings_memory_hint,
                Settings.MIN_MEMORY_MB, Settings.MAX_MEMORY_MB));

        // Tela virtual
        binding.switchTouchpad.setChecked(Settings.isTouchpad(this));
        binding.switchTouchpad.setOnCheckedChangeListener((b, on) -> Settings.setTouchpad(this, on));

        // Sobre
        binding.aboutBrand.setText(Brand.wordmark(this));
        binding.aboutVersion.setText("v" + versionName());
    }

    /** Valor que o Slider aceita: dentro dos limites e num múltiplo do passo a partir do mínimo. */
    private static float snapMemory(int mb) {
        int steps = Math.round((mb - Settings.MIN_MEMORY_MB) / (float) MEMORY_STEP_MB);
        int snapped = Settings.MIN_MEMORY_MB + steps * MEMORY_STEP_MB;
        return Math.max(Settings.MIN_MEMORY_MB, Math.min(Settings.MAX_MEMORY_MB, snapped));
    }

    private void showFont(int sp) {
        binding.fontValue.setText(getString(R.string.settings_font_value, sp));
        binding.fontPreview.setTextSize(sp);
    }

    private void showMemory(int mb) {
        binding.memoryValue.setText(mb + " MB");
    }

    private String versionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName != null ? info.versionName : "?";
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }
}
