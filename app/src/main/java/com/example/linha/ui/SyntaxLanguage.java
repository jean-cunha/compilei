package com.example.linha.ui;

import androidx.annotation.NonNull;

import com.example.linha.project.Syntax;

import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager;
import io.github.rosemoe.sora.lang.analysis.SimpleAnalyzeManager;
import io.github.rosemoe.sora.lang.styling.MappedSpans;
import io.github.rosemoe.sora.lang.styling.Span;
import io.github.rosemoe.sora.lang.styling.SpanFactory;
import io.github.rosemoe.sora.lang.styling.Styles;
import io.github.rosemoe.sora.lang.styling.TextStyle;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/** Linguagem do editor que só pinta palavras-chave, comentários, textos e números. */
final class SyntaxLanguage extends EmptyLanguage {

    private static final long NORMAL = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL);
    private static final long KEYWORD = TextStyle.makeStyle(EditorColorScheme.KEYWORD, 0, true, false, false);
    private static final long COMMENT = TextStyle.makeStyle(EditorColorScheme.COMMENT, 0, false, true, false);
    private static final long LITERAL = TextStyle.makeStyle(EditorColorScheme.LITERAL);
    private static final long ATTRIBUTE = TextStyle.makeStyle(EditorColorScheme.FUNCTION_NAME);

    private final Manager manager;

    SyntaxLanguage(Syntax syntax) {
        this.manager = new Manager(syntax);
    }

    @NonNull
    @Override
    public AnalyzeManager getAnalyzeManager() {
        return manager;
    }

    @Override
    public void destroy() {
        manager.destroy();
        super.destroy();
    }

    private static final class Manager extends SimpleAnalyzeManager<Void> {

        private final Syntax syntax;

        Manager(Syntax syntax) {
            this.syntax = syntax;
        }

        @Override
        protected Styles analyze(StringBuilder text, Delegate<Void> delegate) {
            MappedSpans.Builder builder = new MappedSpans.Builder();
            Pending pending = new Pending(builder);
            pending.put(0, 0, NORMAL);
            int[] lines = {1};
            for (int i = 0; i < text.length(); i++) {
                if (text.charAt(i) == '\n') {
                    lines[0]++;
                }
            }
            syntax.scan(text, (line, start, end, kind) -> {
                if (delegate.isCancelled()) {
                    return;
                }
                pending.put(line, start, styleOf(kind));
                pending.put(line, end, NORMAL);
            });
            pending.flush();
            builder.determine(lines[0] - 1);
            return new Styles(builder.build());
        }

        private static long styleOf(int kind) {
            if (kind == Syntax.KEYWORD) {
                return KEYWORD;
            } else if (kind == Syntax.COMMENT) {
                return COMMENT;
            } else if (kind == Syntax.ATTRIBUTE) {
                return ATTRIBUTE;
            }
            return LITERAL;
        }
    }

    /** Guarda o último span até saber se outro cai no mesmo lugar e o substitui. */
    private static final class Pending {
        private final MappedSpans.Builder builder;
        private boolean has;
        private int line;
        private int column;
        private long style;

        Pending(MappedSpans.Builder builder) {
            this.builder = builder;
        }

        void put(int newLine, int newColumn, long newStyle) {
            if (has && newLine == line && newColumn == column) {
                style = newStyle;
                return;
            }
            flush();
            has = true;
            line = newLine;
            column = newColumn;
            style = newStyle;
        }

        void flush() {
            if (has) {
                Span span = SpanFactory.obtain(column, style);
                builder.add(line, span);
                has = false;
            }
        }
    }
}
