package com.example.linha.project;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Programas com janela em qualquer linguagem: descobre qual kit gráfico o
 * código usa (tkinter, pygame, GTK, SDL2...), que pacotes do Alpine ele pede
 * e como compilar. Também guarda os modelos de projeto com janela.
 * Sem dependência do Android.
 */
public final class Gui {

    /** Kit gráfico que o projeto usa. */
    public enum Kit {
        TKINTER("tkinter", Language.PYTHON, "python3-tkinter", "", false),
        PYGAME("pygame", Language.PYTHON, "py3-pygame mesa-dri-gallium", "", true),
        GTK3("GTK 3", Language.C, "gtk+3.0-dev pkgconf", "$(pkg-config --cflags --libs gtk+-3.0)", false),
        SDL2("SDL2", Language.C, "sdl2-dev pkgconf mesa-dri-gallium", "$(pkg-config --cflags --libs sdl2)", true),
        GLUT("GLUT", Language.C, "freeglut-dev mesa-dev mesa-dri-gallium", "-lglut -lGL -lm", true),
        LOVE("LÖVE", Language.LUA, "love mesa-dri-gallium", "", true),
        JAVA_SWING("Swing/AWT", Language.JAVA, "", "", false);

        /** Nome para mostrar ao usuário. */
        public final String label;
        /** Linguagem principal do kit (C vale também para C++). */
        public final Language language;
        /** Pacotes do Alpine, separados por espaço ({@code ""} se nada). */
        public final String packages;
        /** Flags extras do compilador (C/C++), depois dos arquivos. */
        public final String compileFlags;
        /** Usa OpenGL/SDL: precisa de renderização por software e áudio mudo. */
        public final boolean software;

        Kit(String label, Language language, String packages, String compileFlags, boolean software) {
            this.label = label;
            this.language = language;
            this.packages = packages;
            this.compileFlags = compileFlags;
            this.software = software;
        }
    }

    /** Modelo de projeto novo. */
    public static final class Template {
        public final String label;
        public final Language language;
        public final String fileName;
        public final String code;

        Template(String label, Language language, String fileName, String code) {
            this.label = label;
            this.language = language;
            this.fileName = fileName;
            this.code = code;
        }
    }

    /** Variáveis para OpenGL por software e áudio mudo (o Android não expõe GPU nem som ao proot). */
    public static final String SOFTWARE_ENV = "LIBGL_ALWAYS_SOFTWARE=1 SDL_AUDIODRIVER=dummy ALSOFT_DRIVERS=null";

    private Gui() {
    }

    // ---------- detecção ----------

    private static Pattern pyImport(String names) {
        return Pattern.compile("(?m)^[ \\t]*(?:from[ \\t]+(?:" + names + ")\\b"
                + "|import[ \\t]+(?:[\\w.]+(?:[ \\t]+as[ \\t]+\\w+)?[ \\t]*,[ \\t]*)*(?:" + names + ")\\b)");
    }

    private static final Pattern PY_TK = pyImport("tkinter|Tkinter|turtle");
    private static final Pattern PY_PYGAME = pyImport("pygame");
    private static final Pattern C_GTK = cInclude("gtk/gtk\\.h");
    private static final Pattern C_SDL = cInclude("SDL2/SDL\\w*\\.h|SDL\\.h");
    private static final Pattern C_GLUT = cInclude("GL/glut\\.h|GL/freeglut\\.h");
    private static final Pattern LUA_LOVE = Pattern.compile(
            "\\blove\\s*\\.\\s*(?:load|draw|update|graphics)\\b");

    private static Pattern cInclude(String header) {
        return Pattern.compile("(?m)^[ \\t]*#[ \\t]*include[ \\t]*[<\"][ \\t]*(?:" + header + ")[ \\t]*[>\"]");
    }

    /** Tira comentários {@code #} do Python (linha inteira ou final de linha fora de texto simples). */
    private static String stripHash(String code) {
        return code.replaceAll("(?m)#[^\n]*", "");
    }

    /** Tira comentários {@code --[[ ]]} e {@code --} do Lua. */
    private static String stripLua(String code) {
        return code.replaceAll("(?s)--\\[(=*)\\[.*?\\]\\1\\]", " ").replaceAll("--[^\n]*", "");
    }

    /**
     * Kit gráfico que o código usa, ou {@code null}. Comentários são ignorados.
     * C e C++ usam as mesmas regras.
     */
    public static Kit detect(Language lang, String code) {
        if (lang == null || code == null) {
            return null;
        }
        switch (lang) {
            case JAVA: {
                String c = Language.stripComments(code);
                return c.contains("javax.swing") || c.contains("java.awt") ? Kit.JAVA_SWING : null;
            }
            case PYTHON: {
                String c = stripHash(code);
                if (PY_PYGAME.matcher(c).find()) {
                    return Kit.PYGAME;
                }
                return PY_TK.matcher(c).find() ? Kit.TKINTER : null;
            }
            case C:
            case CPP: {
                String c = Language.stripComments(code);
                if (C_GTK.matcher(c).find()) {
                    return Kit.GTK3;
                }
                if (C_SDL.matcher(c).find()) {
                    return Kit.SDL2;
                }
                return C_GLUT.matcher(c).find() ? Kit.GLUT : null;
            }
            case LUA:
                return LUA_LOVE.matcher(stripLua(code)).find() ? Kit.LOVE : null;
            default:
                return null;
        }
    }

    /**
     * Kit gráfico do projeto para o alvo: olha todos os arquivos da linguagem
     * dele (menos build/, .git, node_modules). Em C/C++ conta também cabeçalhos.
     */
    public static Kit detect(File project, Runner.Target t) throws IOException {
        if (t == null || project == null) {
            return null;
        }
        if (t.language == Language.JAVA) {
            return Projects.usesGui(project) ? Kit.JAVA_SWING : null;
        }
        if (t.language == Language.WEB || t.language == Language.SHELL
                || t.language == Language.GO || t.language == Language.JAVASCRIPT) {
            return null;
        }
        List<File> all = new ArrayList<>();
        Projects.listFiles(project, all);
        StringBuilder text = new StringBuilder();
        boolean entryIncluded = false;
        for (File f : all) {
            String rel = Runner.relativePath(project, f);
            if (rel.startsWith("build/") || rel.contains("/build/")) {
                continue;
            }
            Language l = Language.forFileName(f.getName());
            boolean same = l == t.language
                    || (t.language == Language.C && l == Language.CPP)
                    || (t.language == Language.CPP && l == Language.C);
            if (!same || !Projects.isEditableText(f)) {
                continue;
            }
            entryIncluded |= f.equals(t.entry);
            text.append(Projects.readText(f)).append('\n');
        }
        if (!entryIncluded && t.entry != null && t.entry.isFile() && Projects.isEditableText(t.entry)) {
            text.append(Projects.readText(t.entry));
        }
        return detect(t.language, text.toString());
    }

    // ---------- shell ----------

    /**
     * Trecho de shell que instala os pacotes do kit só se faltarem, avisa no
     * console e mostra o log se falhar. Em C/C++ confere o compilador depois
     * (o proot quebra hard links e o gcc pode sumir; {@code apk fix} conserta).
     * Termina exportando as variáveis de OpenGL por software, se o kit usar.
     *
     * @return {@code ""} se o kit não precisa de nada
     */
    public static String setupSnippet(Kit kit, Language lang) {
        if (kit == null || kit.packages.isEmpty()) {
            return "";
        }
        String log = "/tmp/apk-gui.log";
        String pk = kit.packages;
        StringBuilder sb = new StringBuilder();
        sb.append("GUI_FALTA=''; for p in ").append(pk)
                .append("; do apk info -e \"$p\" > /dev/null 2>&1 || GUI_FALTA=\"$GUI_FALTA $p\"; done; ");
        sb.append("if [ -n \"$GUI_FALTA\" ]; then ")
                .append("echo ").append(Git.quote("> Instalando " + kit.label
                        + " (só na primeira vez, pode demorar)...")).append("; ")
                .append("{ apk add --no-progress $GUI_FALTA > ").append(log).append(" 2>&1 ")
                .append("|| { apk update > ").append(log)
                .append(" 2>&1 && apk add --no-progress $GUI_FALTA >> ").append(log).append(" 2>&1; }; } ")
                .append("|| { cat ").append(log).append("; exit 1; }; fi; ");
        if (lang == Language.C || lang == Language.CPP) {
            String cc = lang == Language.C ? "gcc" : "g++";
            String test = "{ " + cc + " --version; } > /dev/null 2>&1";
            sb.append(test).append(" || { apk fix --no-progress ").append(cc)
                    .append(" musl-dev >> ").append(log).append(" 2>&1; ").append(test).append("; } ")
                    .append("|| { cat ").append(log).append(" 2>/dev/null; exit 1; }; ");
        }
        if (kit.software) {
            sb.append("export ").append(SOFTWARE_ENV).append("; ");
        }
        return sb.toString();
    }

    // ---------- modelos ----------

    private static final List<Template> TEMPLATES = new ArrayList<>();

    static {
        TEMPLATES.add(new Template("Python com janela (tkinter)", Language.PYTHON, "main.py", ""
                + "import tkinter as tk\n"
                + "\n"
                + "cliques = 0\n"
                + "\n"
                + "\n"
                + "def clicar():\n"
                + "    global cliques\n"
                + "    cliques += 1\n"
                + "    rotulo.config(text=f\"Cliques: {cliques}\")\n"
                + "\n"
                + "\n"
                + "janela = tk.Tk()\n"
                + "janela.title(\"Minha janela\")\n"
                + "janela.geometry(\"400x300\")\n"
                + "\n"
                + "rotulo = tk.Label(janela, text=\"Cliques: 0\", font=(\"DejaVu Sans\", 20))\n"
                + "rotulo.pack(pady=40)\n"
                + "tk.Button(janela, text=\"Clique aqui\", command=clicar).pack()\n"
                + "tk.Button(janela, text=\"Fechar\", command=janela.destroy).pack(pady=10)\n"
                + "\n"
                + "janela.mainloop()\n"));
        TEMPLATES.add(new Template("Python jogo (pygame)", Language.PYTHON, "main.py", ""
                + "import pygame\n"
                + "\n"
                + "pygame.init()\n"
                + "tela = pygame.display.set_mode((480, 320))\n"
                + "pygame.display.set_caption(\"Meu jogo\")\n"
                + "relogio = pygame.time.Clock()\n"
                + "\n"
                + "x, vx = 240, 4\n"
                + "rodando = True\n"
                + "while rodando:\n"
                + "    for evento in pygame.event.get():\n"
                + "        if evento.type == pygame.QUIT:\n"
                + "            rodando = False\n"
                + "        elif evento.type == pygame.KEYDOWN and evento.key == pygame.K_ESCAPE:\n"
                + "            rodando = False\n"
                + "\n"
                + "    x += vx\n"
                + "    if x < 20 or x > 460:\n"
                + "        vx = -vx\n"
                + "\n"
                + "    tela.fill((20, 24, 40))\n"
                + "    pygame.draw.circle(tela, (255, 200, 40), (x, 160), 20)\n"
                + "    pygame.display.flip()\n"
                + "    relogio.tick(60)\n"
                + "\n"
                + "pygame.quit()\n"));
        TEMPLATES.add(new Template("C com janela (SDL2)", Language.C, "main.c", ""
                + "#include <SDL2/SDL.h>\n"
                + "\n"
                + "int main(int argc, char *argv[]) {\n"
                + "    (void) argc;\n"
                + "    (void) argv;\n"
                + "    if (SDL_Init(SDL_INIT_VIDEO) != 0) {\n"
                + "        SDL_Log(\"Erro: %s\", SDL_GetError());\n"
                + "        return 1;\n"
                + "    }\n"
                + "    SDL_Window *janela = SDL_CreateWindow(\"Minha janela\", SDL_WINDOWPOS_CENTERED,\n"
                + "            SDL_WINDOWPOS_CENTERED, 480, 320, 0);\n"
                + "    SDL_Renderer *tela = SDL_CreateRenderer(janela, -1, SDL_RENDERER_SOFTWARE);\n"
                + "    int x = 20, vx = 4, rodando = 1;\n"
                + "    while (rodando) {\n"
                + "        SDL_Event e;\n"
                + "        while (SDL_PollEvent(&e)) {\n"
                + "            if (e.type == SDL_QUIT) {\n"
                + "                rodando = 0;\n"
                + "            }\n"
                + "            if (e.type == SDL_KEYDOWN && e.key.keysym.sym == SDLK_ESCAPE) {\n"
                + "                rodando = 0;\n"
                + "            }\n"
                + "        }\n"
                + "        x += vx;\n"
                + "        if (x < 0 || x > 430) {\n"
                + "            vx = -vx;\n"
                + "        }\n"
                + "        SDL_SetRenderDrawColor(tela, 20, 24, 40, 255);\n"
                + "        SDL_RenderClear(tela);\n"
                + "        SDL_SetRenderDrawColor(tela, 255, 200, 40, 255);\n"
                + "        SDL_Rect quadrado = {x, 130, 50, 50};\n"
                + "        SDL_RenderFillRect(tela, &quadrado);\n"
                + "        SDL_RenderPresent(tela);\n"
                + "        SDL_Delay(16);\n"
                + "    }\n"
                + "    SDL_DestroyRenderer(tela);\n"
                + "    SDL_DestroyWindow(janela);\n"
                + "    SDL_Quit();\n"
                + "    return 0;\n"
                + "}\n"));
        TEMPLATES.add(new Template("C com janela (GTK)", Language.C, "main.c", ""
                + "#include <gtk/gtk.h>\n"
                + "\n"
                + "static int cliques = 0;\n"
                + "\n"
                + "static void clicar(GtkWidget *botao, gpointer rotulo) {\n"
                + "    (void) botao;\n"
                + "    char texto[64];\n"
                + "    cliques++;\n"
                + "    snprintf(texto, sizeof texto, \"Cliques: %d\", cliques);\n"
                + "    gtk_label_set_text(GTK_LABEL(rotulo), texto);\n"
                + "}\n"
                + "\n"
                + "int main(int argc, char *argv[]) {\n"
                + "    gtk_init(&argc, &argv);\n"
                + "    GtkWidget *janela = gtk_window_new(GTK_WINDOW_TOPLEVEL);\n"
                + "    gtk_window_set_title(GTK_WINDOW(janela), \"Minha janela\");\n"
                + "    gtk_window_set_default_size(GTK_WINDOW(janela), 400, 300);\n"
                + "    g_signal_connect(janela, \"destroy\", G_CALLBACK(gtk_main_quit), NULL);\n"
                + "\n"
                + "    GtkWidget *caixa = gtk_box_new(GTK_ORIENTATION_VERTICAL, 12);\n"
                + "    gtk_container_set_border_width(GTK_CONTAINER(caixa), 24);\n"
                + "    GtkWidget *rotulo = gtk_label_new(\"Cliques: 0\");\n"
                + "    GtkWidget *botao = gtk_button_new_with_label(\"Clique aqui\");\n"
                + "    g_signal_connect(botao, \"clicked\", G_CALLBACK(clicar), rotulo);\n"
                + "    gtk_box_pack_start(GTK_BOX(caixa), rotulo, TRUE, TRUE, 0);\n"
                + "    gtk_box_pack_start(GTK_BOX(caixa), botao, FALSE, FALSE, 0);\n"
                + "    gtk_container_add(GTK_CONTAINER(janela), caixa);\n"
                + "\n"
                + "    gtk_widget_show_all(janela);\n"
                + "    gtk_main();\n"
                + "    return 0;\n"
                + "}\n"));
        TEMPLATES.add(new Template("Lua jogo (LÖVE)", Language.LUA, "main.lua", ""
                + "-- Jogo do LÖVE: love.load roda uma vez, update e draw rodam a cada quadro.\n"
                + "local x, vx\n"
                + "\n"
                + "function love.load()\n"
                + "  love.window.setTitle(\"Meu jogo\")\n"
                + "  x, vx = 100, 200\n"
                + "end\n"
                + "\n"
                + "function love.update(dt)\n"
                + "  x = x + vx * dt\n"
                + "  if x < 20 or x > love.graphics.getWidth() - 20 then\n"
                + "    vx = -vx\n"
                + "  end\n"
                + "end\n"
                + "\n"
                + "function love.keypressed(tecla)\n"
                + "  if tecla == \"escape\" then\n"
                + "    love.event.quit()\n"
                + "  end\n"
                + "end\n"
                + "\n"
                + "function love.draw()\n"
                + "  love.graphics.setColor(1, 0.8, 0.2)\n"
                + "  love.graphics.circle(\"fill\", x, 300, 20)\n"
                + "  love.graphics.setColor(1, 1, 1)\n"
                + "  love.graphics.print(\"Olá, LÖVE!\", 20, 20)\n"
                + "end\n"));
    }

    /** Modelos de projeto com janela, na ordem de exibição. */
    public static List<Template> templates() {
        return new ArrayList<>(TEMPLATES);
    }
}
