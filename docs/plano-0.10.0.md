# Plano 0.10.0

Pedido do usuário: janelas em outras linguagens, `sudo`/`apt` no terminal, ID do
pacote definitivo, escolher o tema na primeira abertura e nas configurações, e um
visual menos genérico.

## Frente A: janelas automáticas e sudo/apt

Arquivos: `project/Gui.java` (novo), `project/Runner.java`, `project/Projects.java`
(só `screenSetup`/`usesGui`), `linux/ProotEnvironment.java`, `linux/Shims.java` (novo),
trecho de "Executar" do `EditorActivity` (escolha de `gui`), `values/strings_gui.xml`,
testes `GuiTest`, `ShimsTest`, `RunnerTest`.

1. `Gui.detect(Language, código)` devolve o kit gráfico ou `null`:
   - Python: `tkinter`/`turtle` → `python3-tkinter`; `pygame` → `py3-pygame`.
   - C/C++: `gtk/gtk.h` → `gtk+3.0-dev` + `pkg-config gtk+-3.0`;
     `SDL2/SDL.h`/`SDL.h` → `sdl2-dev` + `pkg-config sdl2`;
     `GL/glut.h`/`GL/freeglut.h` → `freeglut-dev` + `-lglut -lGL -lm`.
   - Lua: `love.load`/`love.draw`/`love.update` → `love`, executa `love <pasta>`.
   - Java: igual a hoje (Swing/AWT).
   - Ignora comentários; olha todos os arquivos da linguagem do alvo no projeto.
2. A tela virtual vale para qualquer linguagem: `screenSetup` sai de `Projects`
   para um lugar comum, e `Runner.buildCommand` liga a tela quando `screenSize != null`.
   SDL/GL/LÖVE ganham `mesa-dri-gallium`, `LIBGL_ALWAYS_SOFTWARE=1`,
   `SDL_AUDIODRIVER=dummy`.
3. Pacotes instalados sozinhos na primeira vez, com aviso no console e a correção
   `apk fix` quando o gcc some (problema do proot).
4. Modelos novos de projeto: "Python com janela (tkinter)", "C com janela (SDL2)",
   "Lua com janela (LÖVE)".
5. Atalhos no Linux (`/usr/local/bin`), criados no `prepare`:
   - `sudo`: ignora opções (`-E`, `-H`, `-u root`, `-S`) e roda o comando (já somos root).
   - `apt`/`apt-get`: `update`, `upgrade`, `install`, `remove`/`purge`, `search`, `show`,
     `list --installed`; `-y`/`-q` ignorados; nomes do Ubuntu traduzidos para o Alpine
     (`python3-tk`→`python3-tkinter`, `python3-pip`→`py3-pip`, `build-essential`→`build-base`,
     `python3-pygame`→`py3-pygame`, `libgtk-3-dev`→`gtk+3.0-dev`, `libsdl2-dev`→`sdl2-dev`,
     `pkg-config`→`pkgconf`, `default-jdk`/`openjdk-*-jdk`→`openjdk21`, `nodejs`/`npm`, `golang`→`go`,
     `mysql-server`/`mariadb-server`→`mariadb mariadb-client`, `sqlite3`→`sqlite`, `vim`, `git`, `curl`...).
     Pacote desconhecido: tenta o mesmo nome e, se falhar, sugere `apk search`.
   - `PIP_BREAK_SYSTEM_PACKAGES=1` no ambiente, para `pip install` funcionar.

## Frente B: visual e configurações

Arquivos: `MainActivity`, `ui/ProjectsActivity`, `ui/SettingsActivity` (nova),
`ui/ProjectInfo` (nova), `ui/Themes`, layouts `activity_main`, `activity_projects`,
`item_project`, `activity_settings` e peças novas, `drawable/` novos, `values/strings.xml`,
`menu/projects.xml`, manifesto, trecho `showSettings` do `EditorActivity`, `ThemesTest`.

1. Primeira abertura: boas-vindas com a marca, passo 1 "Escolha o tema" (três cartões
   com miniatura do editor em cada tema; tocar aplica na hora) e passo 2 "Preparar o
   Linux" com o registro num cartão de terminal.
2. Tela de projetos com cara própria: cabeçalho com logo, nome e `~/projetos · N`
   em fonte mono; atalhos (Terminal, Banco de dados, Assistentes IA, Clonar);
   cartões de projeto com selo colorido da linguagem, nome em Space Grotesk e linha
   mono com linguagem, arquivos, tempo desde a última mudança e ramo do Git;
   estado vazio desenhado.
3. Tela de Configurações (no cabeçalho dos projetos e no "Config." do editor):
   Aparência (cartões de tema), Editor (tamanho da letra), Programas (memória),
   Tela virtual (modo touchpad), Sobre (versão, licença GPL-3.0).

## Por último (eu)

- `applicationId` → `io.github.jean_cunha.compilei` (o `namespace` Java continua).
- Compilar, testes, emulador (`emulator-5554`), APK 0.10.0, docs.
