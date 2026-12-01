package com.example.linha.ui;

import android.content.Context;

import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula;
import io.github.rosemoe.sora.widget.schemes.SchemeGitHub;

/** Cores do editor no tema do Compilei: roxo (padrão), verde ou claro. */
public class PocketScheme extends SchemeDarcula {

    /** Esquema do editor que segue o tema escolhido. */
    public static EditorColorScheme create(Context context) {
        String theme = Themes.current(context);
        if (Themes.LIGHT.equals(theme)) {
            EditorColorScheme scheme = new SchemeGitHub();
            int green = 0xFF0B9A63;
            scheme.setColor(EditorColorScheme.SELECTION_INSERT, green);
            scheme.setColor(EditorColorScheme.SELECTION_HANDLE, green);
            scheme.setColor(EditorColorScheme.SELECTED_TEXT_BACKGROUND, 0xFFCDEFE0);
            scheme.setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND, 0xFFA8E3C8);
            scheme.setColor(EditorColorScheme.SCROLL_BAR_THUMB_PRESSED, green);
            return scheme;
        }
        PocketScheme scheme = new PocketScheme();
        if (Themes.GREEN.equals(theme)) {
            int green = 0xFF3DDC97;
            int bg = 0xFF0F1720;
            scheme.setColor(EditorColorScheme.WHOLE_BACKGROUND, bg);
            scheme.setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, bg);
            scheme.setColor(EditorColorScheme.LINE_DIVIDER, bg);
            scheme.setColor(EditorColorScheme.CURRENT_LINE, 0xFF17222E);
            scheme.setColor(EditorColorScheme.LINE_NUMBER_CURRENT, 0xFFE8EEF4);
            scheme.setColor(EditorColorScheme.SELECTION_INSERT, green);
            scheme.setColor(EditorColorScheme.SELECTION_HANDLE, green);
            scheme.setColor(EditorColorScheme.SCROLL_BAR_THUMB_PRESSED, green);
            scheme.setColor(EditorColorScheme.SELECTED_TEXT_BACKGROUND, 0xFF1B3A33);
            scheme.setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND, 0xFF245246);
            scheme.setColor(EditorColorScheme.COMPLETION_WND_BACKGROUND, 0xFF1E2B38);
            scheme.setColor(EditorColorScheme.COMPLETION_WND_CORNER, 0xFF2A3A4A);
            scheme.setColor(EditorColorScheme.COMPLETION_WND_ITEM_CURRENT, 0xFF1B3A33);
            scheme.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_BACKGROUND, 0xFF1E2B38);
        }
        return scheme;
    }

    @Override
    public void applyDefault() {
        super.applyDefault();
        int bg = 0xFF121218;
        setColor(EditorColorScheme.WHOLE_BACKGROUND, bg);
        setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, bg);
        setColor(EditorColorScheme.LINE_DIVIDER, bg);
        setColor(EditorColorScheme.LINE_NUMBER, 0xFF5C5C70);
        setColor(EditorColorScheme.LINE_NUMBER_CURRENT, 0xFFC8C8D4);
        setColor(EditorColorScheme.CURRENT_LINE, 0xFF1A1A24);
        setColor(EditorColorScheme.TEXT_NORMAL, 0xFFE8E8EE);
        setColor(EditorColorScheme.KEYWORD, 0xFF6CA0FF);
        setColor(EditorColorScheme.LITERAL, 0xFFF2A15F);
        setColor(EditorColorScheme.COMMENT, 0xFF6A7385);
        setColor(EditorColorScheme.OPERATOR, 0xFFC8C8D4);
        setColor(EditorColorScheme.FUNCTION_NAME, 0xFF8FD3FF);
        setColor(EditorColorScheme.IDENTIFIER_NAME, 0xFFE8E8EE);
        setColor(EditorColorScheme.IDENTIFIER_VAR, 0xFFE8E8EE);
        setColor(EditorColorScheme.ANNOTATION, 0xFFD7BA7D);
        setColor(EditorColorScheme.BLOCK_LINE, 0xFF2A2A38);
        setColor(EditorColorScheme.BLOCK_LINE_CURRENT, 0xFF4A4A60);
        setColor(EditorColorScheme.SIDE_BLOCK_LINE, 0xFF4A4A60);
        setColor(EditorColorScheme.SELECTION_INSERT, 0xFF7C6CF6);
        setColor(EditorColorScheme.SELECTION_HANDLE, 0xFF7C6CF6);
        setColor(EditorColorScheme.SELECTED_TEXT_BACKGROUND, 0xFF3A3570);
        setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND, 0xFF4D4590);
        setColor(EditorColorScheme.COMPLETION_WND_BACKGROUND, 0xFF1F1F2A);
        setColor(EditorColorScheme.COMPLETION_WND_CORNER, 0xFF2A2A38);
        setColor(EditorColorScheme.COMPLETION_WND_ITEM_CURRENT, 0xFF2C2A52);
        setColor(EditorColorScheme.COMPLETION_WND_TEXT_PRIMARY, 0xFFE8E8EE);
        setColor(EditorColorScheme.COMPLETION_WND_TEXT_SECONDARY, 0xFF9696A6);
        setColor(EditorColorScheme.SCROLL_BAR_THUMB, 0xFF3A3A4A);
        setColor(EditorColorScheme.SCROLL_BAR_THUMB_PRESSED, 0xFF7C6CF6);
        setColor(EditorColorScheme.TEXT_ACTION_WINDOW_BACKGROUND, 0xFF1F1F2A);
        setColor(EditorColorScheme.TEXT_ACTION_WINDOW_ICON_COLOR, 0xFFE8E8EE);
    }
}
