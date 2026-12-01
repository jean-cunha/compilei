# Plano 0.9.0: terminal de verdade, assistentes de IA, banco de dados, Web, touchpad, temas e marca Compilei

Plano de trabalho (feito pelo Opus) para três agentes de código que trabalham **em paralelo**. Cada pacote só edita os arquivos listados como seus. Quando precisa de algo de outro pacote, usa só os **contratos** da seção 1, que ficam fixos. O app só compila com os três pacotes prontos. Depois disso roda `./gradlew testDebugUnitTest assembleDebug`.

O código-fonte compila como Java 11: nada de text blocks, records ou `switch ->`. Métodos `default` em interface podem ser usados. Todo texto de interface e todo comentário fica em português do Brasil, simples e curto. Releia cada arquivo antes de editar.

**Não tocar (nenhum pacote):** `OutputBatcher.java`, `Scrolls.java`, `TarGzExtractor.java`, `project/Git.java`, `ui/Dialogs.java`, `jniLibs/`, `gradle/wrapper/`.

**APIs conferidas hoje com javap:** AAR `terminal-view` e `terminal-emulator` v0.118.1 baixados do JitPack (o `terminal-emulator` traz `jni/{arm64-v8a,x86_64,…}/libtermux.so`; os dois têm minSdk 24). Também conferi o fonte `termux.c` da tag v0.118.1: o `args` é passado como está para o `execvp`, então **`args[0]` é o argv[0]**. Antes de chamar `execvp`, o processo filho roda `clearenv()`, depois `putenv` de cada variável e `chdir(cwd)`.

**Conferido hoje na rede:**
- Maven Central responde 200 para `mariadb-java-client-3.5.1.jar` (735 KB) e `sqlite-jdbc-3.46.1.3.jar` (14 MB).
- No APKINDEX do Alpine v3.24 existem `py3-pymysql` 1.1.2 (community), `busybox-extras` 1.37.0, `mariadb` 11.8.10, `sqlite` 3.53.4 e `bash` 5.3.9.
- No npm: `opencode-ai` 1.19.6 tem builds `linux-{x64,arm64}-musl`; `@google/gemini-cli` 0.71.1; `@openai/codex` 0.172.0.

---

## 1. Contratos fixos entre os pacotes

| Contrato | Quem cria | Quem usa |
|---|---|---|
| `ui/BaseActivity` (abstrata, estende `AppCompatActivity`): `protected boolean usesOwnTopBar()` (padrão false) e `protected boolean canRecreateForTheme()` (padrão true). Toda Activity do app passa a estender `BaseActivity`. | C | A, B, C |
| `ui/Themes`: `PURPLE="roxo"`, `GREEN="verde"`, `LIGHT="claro"`; `static String current(Context)`; `static boolean isLight(Context)`; `static int color(Context, int attrRes)`; `static int[] terminalColors(Context)` (devolve `{texto, fundo, cursor}`); `static void choose(Activity, Runnable onChanged)` | C | A, B |
| Atributos de tema (`values/attrs.xml`): `pdBg pdSurface pdSurface2 pdBorder pdSelected pdAccent pdAccentLight pdOnAccent pdText pdMuted pdFolder pdFolderOther pdJava pdOk pdError`, todos `format="color"`. Os layouts usam `?attr/pdX`; o Java usa `Themes.color(ctx, R.attr.pdX)`. | C | A, B, C |
| Estilos `Theme.Compilei.Purple`, `.Green`, `.Light` e as variantes `*.NoActionBar` (o nome `Theme.Linha` deixa de existir). Estilos de widget `Widget.Linha.IconButton`, `Widget.Linha.NavItem` e `Widget.Linha.PanelButton` mantêm o nome. | C | A (manifesto) |
| `ui/PocketScheme.create(Context)` devolve um `EditorColorScheme` que segue o tema | C | B, C |
| `ui/TerminalActivity`: `EXTRA_DIR` (caminho no Android; continua igual), `EXTRA_COMMAND`, `EXTRA_KEY` e `EXTRA_TITLE` | A | B, C |
| `ui/AssistantsActivity.EXTRA_PROJECT = "project"` | A | B |
| `ui/DatabaseActivity.EXTRA_PROJECT = "project"` (opcional) | C | B |
| O manifesto declara `.ui.AssistantsActivity`, `.ui.DatabaseActivity`, `networkSecurityConfig` e os temas novos | A | todos |
| `drawable/ic_ai.xml` (ícone de "brilho" de IA, 24dp, tint por `?attr`) | A | B |
| `drawable/ic_logo.xml` (novo logo, cores próprias) | C | B (barra de cima) |
| `project/Syntax.forFileName("x.sql")` devolve a sintaxe SQL e `new SyntaxLanguage(syntax)` continua com o mesmo construtor | B | C |
| `vnc/VncView`: `setTouchpadMode(boolean)` e `isTouchpadMode()`. `VncClient.Listener` ganha `default void onRect(int x, int y, int w, int h) {}`. `VncClient`: `BUTTON_RIGHT = 4`, `BUTTON_WHEEL_UP = 8`, `BUTTON_WHEEL_DOWN = 16`. `vnc/ScreenWatch`, descrito em 3.7. | A | B |
| Textos: `strings.xml` é **só do B**. O A cria `values/strings_terminal.xml`; o C cria `values/strings_db.xml` e `values/strings_theme.xml`. Cada pacote usa só os próprios nomes, mais `ok`, `cancel`, `close`, `delete`, `action_terminal` e `app_name`, que continuam no `strings.xml`. | todos | |

**Regra mecânica de tema (cada pacote aplica nos layouts que são seus):** troque `@color/pd_X` por `?attr/pdX`, `@color/console_bg` por `?attr/pdBg`, `@color/console_fg` por `?attr/pdText`, `@color/editor_bar_bg` por `?attr/pdSurface`, `@color/editor_bar_fg` por `?attr/pdMuted`, e `@color/white` no ícone de botão com fundo de destaque por `?attr/pdOnAccent`. No Java, troque `ContextCompat.getColor(this, R.color.pd_X)` por `Themes.color(this, R.attr.pdX)`.

---

## 2. Pacotes e arquivos de cada um

**Pacote A: terminal de verdade, assistentes de IA, serviço, tela virtual (mouse), Gradle e manifesto.**
- Altera: `settings.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml`, `linux/ProotEnvironment.java`, `linux/LinuxProcess.java`, `linux/LinuxService.java`, `linux/ServiceState.java`, `ui/TerminalActivity.java`, `res/layout/activity_terminal.xml`, `vnc/VncView.java`, `vnc/VncClient.java` e `ServiceStateTest`.
- Cria: `linux/Stoppable.java`, `ui/TerminalSessions.java`, `ui/ExtraKeysView.java`, `ui/AssistantsActivity.java`, `project/Assistants.java`, `project/TerminalLinks.java`, `vnc/Touchpad.java`, `vnc/ScreenWatch.java`, `res/layout/activity_assistants.xml`, `res/layout/item_assistant.xml`, `res/menu/terminal.xml`, `res/drawable/ic_ai.xml`, `res/drawable/ic_mouse.xml`, `res/xml/network_security_config.xml` e `res/values/strings_terminal.xml`.
- Testes novos: `AssistantsTest`, `TerminalLinksTest`, `TouchpadTest`, `ScreenWatchTest` e `ProotArgsTest`.
- Apaga: `ui/ClaudeActivity.java`, `project/Claude.java`, `res/layout/activity_claude.xml`, `res/menu/claude.xml` e `ClaudeTest.java`.

**Pacote B: editor, árvore de arquivos, abas lembradas, Web, sintaxe, execução, atalhos Tela e Página, textos.**
- Altera: `ui/EditorActivity.java`, `ui/SyntaxLanguage.java`, `project/Projects.java`, `project/Runner.java`, `project/Language.java`, `project/Syntax.java` e `Settings.java`.
- Altera os layouts `activity_editor.xml`, `part_editor_area.xml`, `part_status_bar.xml`, `part_top_bar.xml`, `part_files_panel.xml`, `part_console.xml`, `item_tab.xml`, `item_tree.xml` e `item_nav.xml`, além de `menu/editor.xml` e `values/strings.xml`.
- Cria: `project/ProjectTree.java`, `project/OpenTabs.java` e `res/drawable/ic_web.xml`.
- Testes: altera `ProjectsTest`, `RunnerTest`, `LanguageTest`, `SyntaxTest` e `EditorActivityTest`; cria `ProjectTreeTest` e `OpenTabsTest`.

**Pacote C: banco de dados, temas, marca Compilei, publicação no GitHub e documentação.**
- Cria: `project/Database.java`, `project/Drivers.java`, `ui/DatabaseActivity.java`, `ui/DatabaseServer.java`, `ui/BaseActivity.java`, `ui/Themes.java`, `res/layout/activity_database.xml`, `res/values/attrs.xml`, `res/values/strings_db.xml`, `res/values/strings_theme.xml`, `res/drawable/ic_launcher_monochrome.xml`, `res/drawable/ic_database.xml`, `res/font/space_grotesk.ttf`, mais `DatabaseTest`, `DriversTest` e `ThemesTest`.
- Altera: `ui/PocketScheme.java`, `ui/ProjectsActivity.java`, `ui/GitActivity.java`, `MainActivity.java`, `res/layout/activity_main.xml`, `activity_projects.xml`, `item_project.xml`, `activity_git.xml`, `menu/projects.xml`, `values/themes.xml`, `values/colors.xml`, `drawable/bg_*.xml`, `drawable/nav_indicator.xml`, `drawable/ic_logo.xml`, `drawable/ic_notification.xml`, `drawable/ic_launcher_foreground.xml`, `drawable/ic_launcher_background.xml` e `mipmap-anydpi/ic_launcher*.xml`.
- Apaga: `mipmap-*/ic_launcher*.webp`.
- Publicação: cria `README.md` e `THIRD_PARTY_NOTICES.md` na raiz e `.github/workflows/build.yml`; altera `.gitignore` na raiz.
- Documentação: altera tudo em `docs/` (seção 7).

---

## 3. Pacote A

### 3.1 Gradle
- `settings.gradle.kts`, em `dependencyResolutionManagement.repositories`: `maven { url = uri("https://jitpack.io"); content { includeGroup("com.github.termux.termux-app") } }`.
- `libs.versions.toml`: `termux = "v0.118.1"`; bibliotecas `termux-terminal-view = { group = "com.github.termux.termux-app", name = "terminal-view", version.ref = "termux" }` e `termux-terminal-emulator` (mesmo grupo e versão).
- `app/build.gradle.kts`: `implementation(libs.termux.terminal.view)` e `implementation(libs.termux.terminal.emulator)`; `versionCode = 10`; `versionName = "0.9.0"`. O `useLegacyPackaging` continua ligado, e assim o `libtermux.so` também é extraído.

### 3.2 Manifesto
- No `<application>`: `android:theme="@style/Theme.Compilei.Purple"` e `android:networkSecurityConfig="@xml/network_security_config"`.
- `EditorActivity`: `@style/Theme.Compilei.Purple.NoActionBar`.
- Tira a `ClaudeActivity`. Acrescenta `.ui.AssistantsActivity` e `.ui.DatabaseActivity`, as duas com o mesmo `configChanges` das outras e `windowSoftInputMode="adjustResize"`.
- `res/xml/network_security_config.xml`: um `<domain-config cleartextTrafficPermitted="true">` com `<domain includeSubdomains="false">127.0.0.1</domain>` e `localhost`. Com targetSdk 28, o tráfego sem TLS vem **bloqueado** por padrão, e a WebView do pacote B abre `http://127.0.0.1:8080`.

### 3.3 Serviço: `Stoppable`
- `linux/Stoppable.java`: `public interface Stoppable { void kill(); }`.
- `LinuxProcess implements Stoppable`. Extrair `public static void killTree(int rootPid)` (descendentes com SIGKILL, filhos primeiro, depois a raiz) a partir do `kill()` atual. O `kill()` passa a chamar esse método.
- `ServiceState`: o mapa vira `Map<Object, Stoppable>`. `attach(Object, Stoppable)` e `List<Stoppable> attached()`. O `ServiceStateTest` continua passando; só ajustar os tipos.
- `LinuxService.attach(Object, Stoppable)`. O `stopAll` chama `kill()` em cada `Stoppable`.
- `ProotEnvironment`, métodos públicos novos:
  - `public Object registerExternal(Stoppable s)` faz `LinuxService.begin` e depois `attach`. Devolve o marcador.
  - `public void unregisterExternal(Object token)` faz `LinuxService.end`.

### 3.4 Linha de comando do proot para terminal (PTY)
Refatorar `startProcess` para usar um montador puro, testável:

```java
/** Argumentos do proot até o comando; sem Android. */
static List<String> buildArgs(String prootPath, String rootfs, String projectsDir,
                              String term, String command)
```

Monta o mesmo que hoje: `--kill-on-exit --link2symlink -0 -r … -b /dev -b /proc -b /sys -b proj:/root/projetos -w /root /usr/bin/env -i HOME=/root USER=root PATH=… JAVA_HOME=… TERM=<term> LANG=C.UTF-8 TMPDIR=/tmp`. Quando `term` não é `"dumb"`, acrescenta `COLORTERM=truecolor`. Fecha com `/bin/sh -c <command>`. O `startProcess` passa `"dumb"`.

API nova:

```java
public static final class PtyCommand {
    public final String executable;  // caminho do libproot.so
    public final String cwd;         // getFilesDir()
    public final String[] args;      // args[0] = executable (é o argv[0])
    public final String[] env;       // PROOT_TMP_DIR, LD_LIBRARY_PATH, PROOT_LOADER, HOME=<rootfs>
}
public PtyCommand ptyCommand(String shellCommand) throws IOException // term = "xterm-256color"
public static String interactiveShell(String linuxDir)
// "cd '<dir>' 2>/dev/null; if [ -x /bin/bash ]; then exec /bin/bash -l; else exec /bin/ash -l; fi"
public void writeProfile() throws IOException // grava etc/profile.d/compilei.sh no rootfs
```

Conteúdo de `compilei.sh`, gravado de novo a cada sessão:
- `export JAVA_HOME=…`
- põe `$JAVA_HOME/bin` no começo do PATH só se ainda não estiver lá (o `/etc/profile` do Alpine reescreve o PATH);
- `PS1='\[\033[1;32m\]\w\[\033[0m\] # '`
- `alias ls='ls --color=auto'`
- `[ -f /root/.compilei/ia.env ] && . /root/.compilei/ia.env`

### 3.5 `ui/TerminalSessions` (registro global, um só no processo)
Mantém as sessões vivas quando a tela fecha ou gira; o serviço segura o app.

```java
final class TerminalSessions implements TerminalSessionClient {
    static final class Entry { final String key; String title; final TerminalSession session; Object token; boolean finished; }
    static TerminalSessions get();
    Entry find(String key);              // sessão viva (ou terminada e ainda não fechada)
    Entry create(Context ctx, String key, String title, String linuxShellCommand) throws IOException;
    List<Entry> all();
    void close(Entry e);                 // mata, tira do serviço, remove
    void attach(TerminalView view, Listener l); void detach(TerminalView view);
    interface Listener { void onFinished(Entry e); void onTitle(Entry e); }
}
```

- `create`: chamar **na thread principal**, porque `TerminalSession` cria um `Handler()` no construtor. Os passos:
  1. `linux.writeProfile()`;
  2. `PtyCommand p = linux.ptyCommand(cmd)`;
  3. `new TerminalSession(p.executable, p.cwd, p.args, p.env, 3000, this)`;
  4. `token = linux.registerExternal(() -> { int pid = s.getPid(); if (pid > 0) LinuxProcess.killTree(pid); s.finishIfRunning(); })`.

  O processo só começa quando a `TerminalView` faz `attachSession`, porque a view chama `initializeEmulator(cols, rows)` ao ganhar tamanho.
- Os métodos do `TerminalSessionClient`:
  - `onTextChanged` repassa para `view.onScreenUpdated()` se houver view ligada;
  - `onSessionFinished` marca `finished`, chama `linux.unregisterExternal(token)` uma vez só e avisa o listener;
  - `onCopyTextToClipboard` usa o `ClipboardManager` e mostra o Toast `term_copied`;
  - `onPasteTextFromClipboard` lê a área de transferência e chama `session.getEmulator().paste(texto)`;
  - `getTerminalCursorStyle` devolve `null`;
  - os métodos de log ficam vazios.
- Chaves: `"shell:" + caminhoLinux`, `"ai:" + id + ":" + caminhoLinux`, `"install:" + id`.

### 3.6 `ui/TerminalActivity` (reescrita) e `ui/ExtraKeysView`
- O layout: `com.termux.view.TerminalView` (`id term_view`, peso 1, focável); depois uma barra de "sessão encerrada" (`term_finished_bar`, gone: texto + botões `term_restart` e `close`); depois `ExtraKeysView` (`id extra_keys`, 44dp); fundo `?attr/pdBg`.
- `onCreate`:
  1. lê os extras. Sem `EXTRA_COMMAND`, a chave é `shell:<dir>` e o comando é `ProotEnvironment.interactiveShell(dir)`. O `dir` vem de `EXTRA_DIR` convertido com `toLinuxPath`, ou é `/root/projetos`;
  2. procura com `TerminalSessions.find(key)` ou cria;
  3. `view.setTerminalViewClient(client)` **antes** de `attachSession`;
  4. tamanho da letra em px pelo `SharedPreferences("terminal").getInt("font_sp", 12)`, com `view.setTextSize(px)`;
  5. `view.setTypeface(Typeface.MONOSPACE)`;
  6. aplica as cores do tema: `int[] c = Themes.terminalColors(this)`, copiadas para `TerminalColors.COLOR_SCHEME.mDefaultColors` nos índices `TextStyle.COLOR_INDEX_FOREGROUND/BACKGROUND/CURSOR` (256, 257, 258); depois `session.getEmulator().mColors.reset()` (o emulador pode ser null antes do tamanho, então repetir em `onEmulatorSet()`);
  7. o título é `EXTRA_TITLE`, ou `term_title_project`.
- `TerminalViewClient`:
  - `onScale(f)`: se `f < 0.9f || f > 1.1f`, muda a letra em ±1 sp (entre 8 e 32), grava, chama `setTextSize` e devolve `1f`; senão devolve `f`;
  - `onSingleTapUp` mostra o teclado (`imm.showSoftInput(view, 0)`);
  - `shouldBackButtonBeMappedToEscape` → false; `shouldEnforceCharBasedInput` → true; `shouldUseCtrlSpaceWorkaround` → false; `isTerminalViewSelected` → true;
  - `onLongPress` → false, e aí a `TerminalView` abre a seleção com Copiar/Colar sozinha;
  - `readControlKey()` e `readAltKey()` vêm do `ExtraKeysView`; `readShiftKey()` e `readFnKey()` → false;
  - `onKeyDown`, `onKeyUp` e `onCodePoint` devolvem false e chamam `extraKeys.post(extraKeys::clearOnce)`;
  - `onEmulatorSet` aplica as cores;
  - os métodos de log ficam vazios.
- `ExtraKeysView extends HorizontalScrollView`: uma linha de botões `ESC TAB CTRL ALT ← ↑ ↓ → HOME END PGUP PGDN - / | ~`.
  - CTRL e ALT são alternâncias que valem para uma tecla (destaque com `?attr/pdSelected`); `clearOnce()` desliga as duas.
  - As outras teclas: para ESC, TAB, setas, HOME, END e PGUP/PGDN, `String code = KeyHandler.getCode(keyCode, mods, emu.isCursorKeysApplicationMode(), emu.isKeypadApplicationMode())`, com `mods = (ctrl ? KeyHandler.KEYMOD_CTRL : 0) | (alt ? KEYMOD_ALT : 0)`. Se `code != null`, `session.write(code)`. No ESC, `session.write("\u001b")`.
  - Para `- / | ~`: `view.inputCodePoint(cp, ctrl, alt)`. Depois `clearOnce()`.
  - Toque longo no botão repete a tecla a cada 80 ms.
- `onDestroy`: `TerminalSessions.detach(view)`. A sessão continua. Na primeira vez que o usuário sai com uma sessão viva, aparece o Toast `term_still_running` (preferência `"warned"`).
- Menu `menu/terminal.xml`:
  - `term_paste` e `term_copy_all` (`emu.getScreen().getTranscriptTextWithFullLinesJoined()`);
  - `term_open_link`: `TerminalLinks.find(transcript)`; se não achar nada, Toast `term_no_links`; com um link, abre direto; com vários, `setItems` com os 10 últimos;
  - `term_tools`: `session.write("apk add vim nano htop bash less\r")`;
  - `term_sessions`: lista `all()`; ao tocar, troca com `view.attachSession` e atualiza o título;
  - `term_end`: confirma e chama `close(entry)`.
- Sessão terminada: mostra `term_finished_bar` com `getString(term_finished, session.getExitStatus())`. `term_restart` fecha a sessão e cria outra com a mesma chave e o mesmo comando; `close` chama `finish()`.
- `project/TerminalLinks` (pura): `static List<String> find(String text)` com o regex `https?://[^\s"'<>\u0007\u001b]+`, tirando do fim `).,;:` sobrando. Devolve sem repetir, na ordem.

### 3.7 Tela virtual: modo touchpad (padrão) e `ScreenWatch`
`vnc/Touchpad.java` (puro, sem Android):

```java
public static final float TAP_MAX_MS = 220, DOUBLE_TAP_GAP_MS = 300, WHEEL_STEP_DP = 36;
public static float gain(float speedDpPerMs)            // clamp(0.8 + 1.4 * speed, 0.8, 3.0)
public static float[] move(float cx, float cy, float dxPx, float dyPx, float gain,
                           float pxPerFbPixel, int fbW, int fbH)  // soma e limita a [0, fbW-1] x [0, fbH-1]
public static boolean isTap(long dtMs, float distPx, float slopPx)
public static final int UNDECIDED = 0, SCROLL = 1, PINCH = 2;
public static int classifyTwoFinger(float spanRatio, float focusMovePx, float slopPx)
// |ln(spanRatio)| > ln(1.15) → PINCH; focusMove > 2*slop e |ln(spanRatio)| < ln(1.08) → SCROLL; senão UNDECIDED
public static int wheelSteps(float accumulatedDyPx, float stepPx)   // inteiro com sinal, truncado
public static float followPan(float pan, float cursorViewPos, float viewSize, float margin)
// se o cursor sair de [margin, viewSize - margin], move o pan para trazê-lo de volta
```

`VncView`:
- Campos `boolean touchpad = true`, `float cursorX, cursorY` (pixels da tela do Linux, começando no centro), mais o estado dos gestos.
- **Cursor próprio:** em `onDraw`, depois da imagem, desenha uma seta (`Path` de 7 pontos, preenchimento branco e contorno preto de 1.5dp, cerca de 18dp) em `dest.left + cursorX * escala`. Só desenha no modo touchpad.
- **Um dedo, modo touchpad:**
  - mover além do slop move o cursor de forma relativa: `Touchpad.move(..., gain(velocidade em dp/ms), dest.width()/fbW)` e depois `sendPointer(cx, cy, botões)`;
  - toque rápido (`isTap`) é um clique esquerdo no cursor (aperta e solta). Não há espera: dois toques dão um duplo clique;
  - dedo de novo até `DOUBLE_TAP_GAP_MS` depois de um toque, perto do mesmo ponto, e arrastando: aperta o esquerdo, move e solta ao levantar (arrastar).
- **Dois dedos:**
  - classifica com `classifyTwoFinger`. PINCH faz o zoom de hoje (`onScale` e pan pelo foco, até o fim do gesto). SCROLL acumula o dy do foco e, a cada passo de `WHEEL_STEP_DP`, manda `BUTTON_WHEEL_UP` (dedos descendo) ou `BUTTON_WHEEL_DOWN`: aperta e solta no cursor. Com zoom maior que 1, o movimento horizontal no modo SCROLL move o pan;
  - dois dedos que descem e sobem em até 250 ms, quase parados, dão clique direito (`BUTTON_RIGHT`).
- **Zoom acompanha o cursor:** depois de cada movimento, com `zoom > 1`, aplica `followPan` em x e y com margem de 15% da view.
- **Modo toque direto:** `touchpad == false` mantém exatamente o `onTouchEvent` de hoje (passa para `onTouchDirect`).
- `setTouchpadMode(boolean)` e `isTouchpadMode()` chamam `invalidate()`.

`VncClient`:
- Constantes de botão (seção 1).
- `Listener.onRect(x, y, w, h)` com implementação `default` vazia. Chamar para cada retângulo Raw e CopyRect, depois de aplicado.

`vnc/ScreenWatch.java` (puro):

```java
public ScreenWatch(long quietMs /*1500*/, float minFraction /*0.2f*/, long minGapMs /*10000*/)
public void panelHidden(long now); public void panelShown(long now);
/** Devolve true se a tela deve abrir sozinha agora. */
public boolean onRect(int w, int h, int screenW, int screenH, long now);
public boolean hasUnseen();
```

Regra: com o painel escondido, qualquer retângulo marca `unseen = true`. A tela abre sozinha só se as quatro condições valerem ao mesmo tempo:
- `w * h >= minFraction * screenW * screenH`;
- nenhum retângulo chegou nos `quietMs` anteriores (assim a tela estava parada; uma janela nova aparece depois de um período sem mudança, e uma animação nunca reabre);
- o painel foi escondido há mais de `quietMs`;
- a última abertura automática foi há mais de `minGapMs`.

### 3.8 Assistentes de IA
`project/Assistants.java` (puro):

```java
public enum Assistant { CLAUDE, GEMINI, CODEX, OPENCODE }
public static String label(Assistant a)        // "Claude Code", "Gemini CLI", "Codex (ChatGPT)", "OpenCode"
public static String binPath(Assistant a)      // "usr/local/bin/claude" | ".../gemini" | ".../codex" | ".../opencode"
public static boolean isInstalled(File rootfs, Assistant a)
public static String installCommand(Assistant a, String alpineArch)
public static String openCommand(Assistant a, String linuxProjectPath)
public static String removeCommand(Assistant a)
public static String keyVariable(Assistant a)  // ANTHROPIC_API_KEY | GEMINI_API_KEY | OPENAI_API_KEY | null
public static void saveKey(File rootfs, Assistant a, String value) throws IOException // root/.compilei/ia.env, permissão 600
public static void removeKey(File rootfs, Assistant a) throws IOException
public static boolean hasKey(File rootfs, Assistant a)
public static void migrateLegacy(File rootfs)  // root/.pocketdev-claude-env → linha no ia.env; apaga o antigo
```

- **Instalação** (sem esconder a saída, porque roda no terminal):
  - CLAUDE: vem do `Claude.installCommand` de hoje (versão 2.1.333, `apk add --no-progress libgcc libstdc++ ripgrep`, `wget -O-` sem `-q` para mostrar o progresso, `tar -xzO package/claude`). Começa com `echo '> Instalando o Claude Code (só na primeira vez, cerca de 180 MB)...'`.
  - Os do npm usam um começo comum: `echo '> Instalando Node.js e npm (só na primeira vez)...'; { command -v npm >/dev/null 2>&1 || apk add --no-progress nodejs npm || { apk update && apk add --no-progress nodejs npm; }; } && echo '> Instalando <nome> (só na primeira vez, pode demorar)...' && npm install -g --no-fund --no-audit <pacote> && <bin> --version && echo '> <nome> instalado.'`.
  - Pacotes: `@google/gemini-cli@0.71.1`, `@openai/codex@0.172.0`, `opencode-ai@1.19.6`. O OpenCode não foi testado no app; ver riscos.
- **Abrir** (base: `cd '<proj>' && export DISABLE_AUTOUPDATER=1 && `):
  - CLAUDE: `echo '> Dica: digite /login para entrar com a assinatura (Pro/Max).' && exec claude`, com `USE_BUILTIN_RIPGREP=0`. Como root o modo interativo funciona; não usar `--dangerously-skip-permissions`;
  - GEMINI: `export NO_BROWSER=true && exec gemini` (sem navegador, ele mostra o link);
  - CODEX: `{ [ -f /root/.codex/auth.json ] || [ -n "$OPENAI_API_KEY" ] || codex login --device-auth; } && exec codex`;
  - OPENCODE: `echo '> Dica: para escolher o provedor, rode opencode auth login.' && exec opencode`.

  O `ia.env` é lido pelo `profile.d`. Por garantia, comece também com `[ -f /root/.compilei/ia.env ] && . /root/.compilei/ia.env;`.
- **Remover:** CLAUDE: `rm -f /usr/local/bin/claude`. Os do npm: `npm uninstall -g <pacote sem versão>`. O login guardado em `/root/.claude`, `/root/.gemini`, `/root/.codex` e `/root/.config/opencode` fica.

`ui/AssistantsActivity`:
- Um `ScrollView` com os quatro cartões de `item_assistant.xml`: ícone (`ic_claude` no Claude, `ic_ai` nos outros), nome, situação (`ai_installed` ou `ai_not_installed`), descrição (`ai_desc_*`), tamanho aproximado (`ai_size_*`) e os botões Instalar / Abrir / Remover, mais ⋮ "Chave de API", que só aparece quando `keyVariable != null`.
- Todos os botões abrem a `TerminalActivity`:
  - Instalar: chave `install:<id>`; comando `installCommand + "; echo; echo '> Toque em Voltar para continuar.'"`;
  - Abrir: chave `ai:<id>:<proj>`; se já houver uma sessão viva, ela só é religada;
  - Remover: pede confirmação e usa a chave `install:<id>`.
- `onResume` atualiza a situação de cada cartão. No `onCreate`, chama `Assistants.migrateLegacy`.
- Sem projeto, a pasta é `/root/projetos`.

### 3.9 Strings do A (`values/strings_terminal.xml`)
`term_title` "Terminal"; `term_title_project` "Terminal: %1$s"; `term_copy_all` "Copiar tudo"; `term_paste` "Colar"; `term_open_link` "Abrir link"; `term_no_links` "Nenhum link na tela."; `term_tools` "Instalar vim, nano, htop e bash"; `term_sessions` "Sessões abertas"; `term_end` "Encerrar sessão"; `term_end_confirm` "Encerrar esta sessão? O que estiver rodando nela para."; `term_finished` "Sessão encerrada (código %1$d)"; `term_restart` "Abrir de novo"; `term_still_running` "O terminal continua aberto. Para fechar: ⋮ → Encerrar sessão, ou digite exit."; `term_copied` "Copiado".

Os textos da seleção da biblioteca vêm em inglês e são substituídos com os mesmos nomes: `copy_text` "Copiar", `paste_text` "Colar", `text_selection_more` "Mais".

`ai_title` "Assistentes de IA"; `ai_install` "Instalar"; `ai_open` "Abrir"; `ai_remove` "Remover"; `ai_installed` "Instalado"; `ai_not_installed` "Não instalado"; `ai_remove_confirm` "Remover %1$s? O login e as conversas guardadas ficam."; `ai_key` "Chave de API"; `ai_key_help` "Opcional. Cole a chave (%1$s). Fica só neste celular, na pasta privada do app."; `ai_key_saved` "Chave salva."; `ai_key_removed` "Chave removida."; `ai_project` "Abre na pasta do projeto %1$s. O que ele mudar aparece no editor.".

`ai_desc_claude` "Claude Code, da Anthropic. Entre com a assinatura digitando /login, ou use uma chave de API."; `ai_desc_gemini` "Gemini CLI, do Google. Entre com a conta Google ou use uma chave. Tem uso grátis."; `ai_desc_codex` "Codex, da OpenAI. Entre com a conta do ChatGPT (código no navegador) ou use uma chave."; `ai_desc_opencode` "OpenCode, de código aberto. Funciona com vários provedores, inclusive modelos grátis.".

`ai_size_claude` "cerca de 180 MB"; `ai_size_node` "cerca de 60 MB com o Node.js"; `screen_mode_touchpad` "Touchpad"; `screen_mode_direct` "Toque direto".

### 3.10 Testes do A
- `AssistantsTest`:
  - o comando de instalação do Gemini contém `@google/gemini-cli@0.71.1`, `apk add --no-progress nodejs npm`, `(só na primeira vez` e `apk update`;
  - o do Claude contém `claude-code-linux-arm64-musl-2.1.333.tgz` para `aarch64` e `x64` para `x86_64`;
  - o comando de abrir o Codex contém `codex login --device-auth` e `exec codex`;
  - o de abrir o Gemini contém `NO_BROWSER=true` e `cd '/root/projetos/P'`;
  - um projeto com aspas no nome sai quotado;
  - `saveKey` e `removeKey` num diretório temporário: o arquivo tem `export GEMINI_API_KEY='…'`; trocar a chave substitui a linha sem duplicar; `removeKey` tira só aquela variável;
  - `migrateLegacy` move a linha e apaga o arquivo antigo.
- `TerminalLinksTest`: acha o link do OAuth do Claude no meio de texto ANSI; tira o `.` e o `)` do fim; não repete.
- `TouchpadTest`: `gain(0)` = 0.8 e `gain(10)` = 3.0; `move` respeita os limites; `isTap`; `classifyTwoFinger` (ratio 1.3 é PINCH; ratio 1.0 com movimento de 100 e slop 10 é SCROLL; 1.05 parado é UNDECIDED); `wheelSteps(-80, 36)` = -2; `followPan` não mexe com o cursor dentro da margem e traz o cursor de volta quando ele sai.
- `ScreenWatchTest`: retângulo grande depois de 2 s parado e de 2 s escondido abre; retângulos a cada 100 ms nunca abrem; retângulo pequeno não abre mas marca `hasUnseen`; não abre de novo antes de 10 s.
- `ProotArgsTest`: `buildArgs` com `xterm-256color` contém `TERM=xterm-256color` e `COLORTERM=truecolor`, termina com `/bin/sh`, `-c` e o comando; com `"dumb"` não tem `COLORTERM`.
- `ServiceStateTest`: o anexo aceita um `Stoppable` e `attached()` devolve ele.

---

## 4. Pacote B

### 4.1 Árvore do projeto inteiro (bug 3)
`project/ProjectTree.java` (puro):

```java
public static final class Node { public final File file; public final int depth; public final boolean dir; }
public static List<Node> build(File project, Set<String> collapsed, int max) // começa na raiz do projeto
public static boolean isHidden(File project, File f) // Projects.isSkippedName || (pasta "build" na raiz)
public static boolean isInside(File project, File f)  // caminho canônico, sem escapar com ".."
public static File targetDir(File project, File selectedDir, File openFile)
// selectedDir (se pasta e dentro do projeto) → pasta do arquivo aberto → Projects.sourceDir(project)
```

Pastas vêm primeiro, depois arquivos; cada grupo em ordem alfabética sem diferenciar maiúsculas. Links simbólicos aparecem, mas não se entra neles.

`EditorActivity`:
- `refreshTree` usa `ProjectTree.build(project, collapsed, MAX_TREE_ENTRIES)`. Some `addToTree`.
- Novo campo `File selectedDir`. Tocar numa pasta recolhe ou expande e também a seleciona (fundo `bg_tree_selected`).
- O toque longo numa pasta mostra Novo arquivo aqui / Nova pasta aqui / Renomear / Apagar.
- `files_add`, `btn_new_class` e `btn_new_tab` criam em `ProjectTree.targetDir(project, selectedDir, arquivoAberto)`.

`Projects.java`:
- `public static File createFile(File project, File dir, String input)`. A versão de dois parâmetros chama esta com `sourceDir(project)`.
  - Nomes qualificados (`util.Calculadora`) continuam iguais: sempre a partir de `sourceDir`.
  - Nome simples de classe (`Foo.java`, ou sem ponto num projeto com Java): se `dir` está dentro de `sourceDir`, o pacote é o caminho relativo com pontos (cada parte tem de ser identificador Java não reservado; senão o erro `"Nome inválido para pacote Java: " + parte`); senão cria em `sourceDir` sem pacote.
  - Outros arquivos: criados em `dir`, com as regras de hoje (`SAFE_FILE_NAME`, modelos).
- `public static File createFolder(File project, File parent, String name)`:
  - se o projeto tem `src/`, tem `.java` e `parent` está dentro de `sourceDir`, aplica a regra de pacote de hoje (`a.b` vira pastas aninhadas, identificadores Java);
  - senão o nome segue `SAFE_FILE_NAME` (ponto pode, barra não, sem pasta aninhada);
  - erro se a pasta já existe.
- `createPackage(project, name)` continua: chama `createFolder(project, sourceDir(project), name)`.
- O botão `btn_new_package` passa a ter o texto `new_folder` (já existe) e chama `createFolder` com o destino; título `new_folder_title`, dica `new_folder_hint`.

### 4.2 Abas lembradas
`project/OpenTabs.java` (puro):

```java
public static final class Saved { public final List<String> paths; public final int current; }
public static String encode(List<String> relPaths, int current) // "v1\n<current>\n<rel>\n<rel>…" (pula caminho com \n)
public static Saved decode(String s)                             // null ou lixo → lista vazia, current -1
public static String relative(File project, File f)             // com "/"
public static File resolve(File project, String rel)            // null se sair do projeto
```

`EditorActivity`:
- `saveTabs()` grava em `getSharedPreferences("tabs", MODE_PRIVATE)` com a chave `project.getName()`. Roda em `onPause` (depois de `saveAll`), em `openFile`, em `closeTab` e na troca de aba.
- No `onCreate`, antes da lógica de hoje: decodifica, abre os arquivos que existem e que `isEditableText` aceita, na ordem, e seleciona o `current` (limitado ao tamanho da lista). Só sem nenhuma aba restaurada é que vale o comportamento de hoje (`Runner.find`, depois o primeiro arquivo).

### 4.3 Atalho sempre visível para a Tela e a Página (pedido 4)
- `part_status_bar.xml`: depois de `status_problems`, dois "chips" (`TextView` com `drawableStart`, fundo `bg_tree_selected`, padding de 8dp e altura de 26dp):
  - `status_screen`, com `ic_screen` e o texto `status_chip_screen`;
  - `status_web`, com `ic_web` e o texto `status_chip_web`;
  
  Os dois começam `gone`.
- `updateChips()`:
  - `status_screen` aparece se `hasScreen && screenPanel != VISIBLE`; `status_web` aparece se `hasWeb && webPanel != VISIBLE`;
  - quando `screenWatch.hasUnseen()`, o fundo do chip da tela fica `?attr/pdAccent` e o texto `?attr/pdOnAccent`;
  - tocar abre o painel, chama `screenWatch.panelShown(now)` e `updateChips()`. Esconder o painel (`screen_close`) chama `panelHidden(now)` e `updateChips()`.
- `startScreen`: cria `screenWatch = new ScreenWatch(1500, 0.2f, 10000)`. No `Listener.onRect` chama `runOnUiThread`; se o painel estiver escondido e `screenWatch.onRect(...)` devolver true, abre o painel e mostra o Toast `screen_back`; sempre chama `updateChips()`.
- O item ⋮ "Mostrar tela" continua.

### 4.4 Botão de modo na tela virtual (pedido 5)
- Na barra do `screen_panel`, antes de `screen_fit`, entra `ImageButton screen_mode` com `@drawable/ic_mouse` (do A) e a descrição `screen_mode_touchpad`.
- Ao tocar, inverte `Settings.isTouchpad`, chama `area.screen.setTouchpadMode(...)` e mostra o Toast `getString(R.string.screen_mode_now, rótulo)`, com o rótulo `screen_mode_touchpad` ou `screen_mode_direct`.
- `setUpScreen` aplica o valor guardado.
- `Settings`: chave `vnc_touchpad`, padrão true; `isTouchpad(Context)` e `setTouchpad(Context, boolean)`.

### 4.5 Projetos Web (pedido 7)
- `Language.WEB("HTML/CSS", new String[]{"html","htm"}, new String[]{"css"})`:
  - `entryFileName()` = `index.html`; `needsMain()` e `compiles()` = false; `countErrors` = 0;
  - `installSnippet()` = `install("command -v busybox-extras", "busybox-extras", "/tmp/apk-web.log", "> Instalando o servidor da página (só na primeira vez)...")`;
  - `template()`: HTML5 com `lang="pt-BR"`, `<meta charset="utf-8">`, viewport, `<link rel="stylesheet" href="style.css">`, `<h1>Olá!</h1>`, um botão e `<script src="script.js"></script>`;
  - `extraFiles()` devolve `String[][]` (vazio nas outras linguagens), com `style.css` (fundo escuro, fonte do sistema, botão arredondado) e `script.js` (o clique no botão troca o texto do `h1`);
  - **não** entra em `ENTRY_NAMES`.
- `Projects.create`: depois do arquivo de entrada, grava os `extraFiles` na mesma pasta.
- `Runner`:
  - `public static final int WEB_PORT = 8080`;
  - `public static String webUrl(File project, File entry)` = `"http://127.0.0.1:8080/"` mais o caminho relativo, cada parte com `URLEncoder.encode(...,"UTF-8").replace("+","%20")`; `index.html` na raiz vira só `/`;
  - em `find`:
    - arquivo `.html` aberto vira alvo WEB com ele mesmo;
    - `.css` aberto vira alvo WEB com `index.html` da raiz, se existir, ou com o primeiro `.html`;
    - `.js` aberto com `index.html` na raiz e **sem** `package.json` vira WEB; senão continua JAVASCRIPT;
    - sem arquivo aberto, depois do laço de `ENTRY_NAMES`: se a raiz tem `index.html`, WEB;
  - comando WEB: `<install>cd 'P' && pkill -f 'httpd -f -v -p 127.0.0.1:8080' 2>/dev/null; echo '> Página em http://127.0.0.1:8080/' && echo '> Toque em Parar para desligar o servidor.' && echo && exec busybox-extras httpd -f -v -p 127.0.0.1:8080 -h .`.
- `part_editor_area.xml`: `web_panel` no mesmo `FrameLayout` da tela e com o mesmo jeito. A barra tem `web_title` (peso 1), `web_reload` (`ic_arrow_down` girado ou um novo `ic_reload`, que o B pode criar), `web_open` ("abrir no navegador", `ic_web`) e `web_close` (`ic_code`). Abaixo, `android.webkit.WebView web_view`.
- `EditorActivity`:
  - `setUpWeb()`: `setJavaScriptEnabled(true)`, `setDomStorageEnabled(true)`, `setCacheMode(LOAD_NO_CACHE)` e um `WebViewClient` que, em `onReceivedError` do quadro principal enquanto `webRetries < 30`, faz `postDelayed(reload, 400)`;
  - em `run()`, se o alvo é WEB, depois do `launch` chama `showWeb(Runner.webUrl(...))`: painel visível, `hasWeb = true`, título `web_title`, `webRetries = 0`, `clearCache(true)`, `loadUrl`;
  - `onProgramExit` com WEB: título `web_title_stopped`;
  - `web_reload`: `clearCache(true)` e `reload()`;
  - `web_open`: `Intent.ACTION_VIEW` com a URL;
  - item ⋮ `action_open_port` "Ver página de um servidor…": pede a porta (1 a 65535) e mostra `http://127.0.0.1:<porta>/` no painel. Serve para Flask, Node e outros;
  - `onDestroy`: `webView.destroy()`.

### 4.6 Sintaxe HTML, CSS e SQL
- `Syntax`: novo `public static final int ATTRIBUTE = 4;`. `forFileName`: `html`/`htm` dão `HTML`, `css` dá `CSS`, `sql` dá `SQL`.
- HTML (varredura própria):
  - `<!-- … -->` é COMMENT (várias linhas);
  - `<` ou `</` seguido de nome: o nome é KEYWORD;
  - dentro da tag, até `>`: nomes de atributo são ATTRIBUTE e valores entre aspas são LITERAL;
  - `<!DOCTYPE` é KEYWORD;
  - o texto fora das tags não tem cor, e o conteúdo de `<script>` e `<style>` também fica sem cor (simples, de propósito).
- CSS:
  - `/* */` é COMMENT; aspas e números (com unidade e `%`) são LITERAL; `#abc123` é LITERAL;
  - dentro de `{}`, o nome antes de `:` é ATTRIBUTE;
  - fora de `{}`, seletores (`.x`, `#x`, `tag`) e `@media` são KEYWORD.
- SQL: varredura geral com as palavras em maiúsculas, sem diferenciar maiúsculas. Comentários `--` e `/* */`; aspas simples e duplas; crase é LITERAL. Palavras: `SELECT FROM WHERE INSERT INTO VALUES UPDATE SET DELETE CREATE TABLE DATABASE SCHEMA DROP ALTER ADD COLUMN PRIMARY KEY FOREIGN REFERENCES NOT NULL DEFAULT AUTO_INCREMENT AUTOINCREMENT UNIQUE INDEX JOIN LEFT RIGHT INNER OUTER CROSS ON AS AND OR IN IS LIKE BETWEEN ORDER BY GROUP HAVING LIMIT OFFSET DISTINCT COUNT SUM AVG MIN MAX INT INTEGER BIGINT VARCHAR TEXT CHAR DATE DATETIME TIMESTAMP BOOLEAN DECIMAL FLOAT DOUBLE REAL BLOB IF EXISTS SHOW TABLES DATABASES USE DESCRIBE EXPLAIN UNION ALL CASE WHEN THEN ELSE END TRUE FALSE GRANT REVOKE TO IDENTIFIED USER BEGIN COMMIT ROLLBACK TRANSACTION VIEW TRIGGER PRAGMA WITH ASC DESC`. Para isso, um campo `ignoreCase` no construtor.
- `SyntaxLanguage`: ATTRIBUTE vira `TextStyle.makeStyle(EditorColorScheme.FUNCTION_NAME)`.

### 4.7 Jars de `lib/` no classpath (pedido 6)
`Projects.buildRunCommand`: logo depois do `mkdir -p "$B"`, monta `CP="$B/classes"; for j in lib/*.jar; do [ -e "$j" ] && CP="$CP:$j"; done && `. O `javac` passa a usar `-cp "$CP" -d "$B/classes"` e o `java` usa `-cp "$CP"`. O comando roda com `cd` na raiz do projeto, por isso `lib/` é relativo.

### 4.8 Pontos de entrada e o resto do editor
- `part_top_bar.xml`: `btn_claude` vira `btn_ai`, com `@drawable/ic_ai` e a descrição `action_assistants`. O `ic_logo` continua ali; o C troca o desenho.
- `openClaude` vira `openAssistants()`, que abre a `AssistantsActivity` com `EXTRA_PROJECT`. O item ⋮ `action_claude` vira `action_ai` ("Assistentes de IA"). Item ⋮ novo `action_database`: abre a `DatabaseActivity` com `EXTRA_PROJECT`.
- `showSettings`: os itens são Tamanho da letra, Memória e `settings_theme` (com o nome do tema atual, de `strings_theme`; usar `Themes.choose`). O "Conta do Claude" sai. Depois que o tema muda: se `running`, Toast `theme_later`; senão `recreate()`.
- `EditorActivity extends BaseActivity`, com `usesOwnTopBar()` = true e `canRecreateForTheme()` = `!running`. Usa `editor.setColorScheme(PocketScheme.create(this))`. As 13 chamadas `getColor(R.color.pd_*)` viram `Themes.color(this, R.attr.pd*)`.
- `no_main`: acrescentar `.html`.
- Converter todos os layouts do B para `?attr` (regra da seção 1).

### 4.9 `strings.xml` (só o B mexe)
**Marca:**
- `app_name` "Compilei";
- em `setup_info` e `notifications_message`, trocar PocketDev por Compilei;
- `service_title` "Compilei: Linux ativo";
- `service_channel_description` "Aparece enquanto um programa, o terminal, um assistente de IA, o banco de dados ou o Git estão rodando, para o Android não encerrá-los.".

**Apagar:** todos os `claude_*`, mais `action_claude`, `term_hint`, `term_ctrl_c`, `term_ctrl_d` e `term_clear`. Antes, confirmar com grep que só a `ClaudeActivity` e o terminal antigo usavam.

**Novas:**
- `action_assistants` e `action_ai`: "Assistentes de IA"; `action_database` "Banco de dados";
- `new_folder_title` "Nova pasta"; `new_folder_hint` "imagens (em src de Java: com.exemplo)"; `new_here_file` "Novo arquivo aqui"; `new_here_folder` "Nova pasta aqui";
- `status_chip_screen` "Tela"; `status_chip_web` "Página"; `screen_back` "A tela do programa mudou: voltei para ela."; `screen_mode_now` "Mouse: %1$s";
- `web_title` "Página"; `web_title_stopped` "Página (servidor parado)"; `web_reload` "Recarregar"; `web_open` "Abrir no navegador";
- `action_open_port` "Ver página de um servidor…"; `open_port_title` "Porta do servidor"; `open_port_hint` "8080"; `open_port_invalid` "Porta inválida.";
- `settings_theme` "Tema: %1$s"; `theme_later` "Tema salvo. Ele vale quando o programa parar e o projeto for aberto de novo.".

### 4.10 Testes do B
- `ProjectTreeTest`: mostra `README.md` e `notas/` na raiz de um projeto Java com `src/`; esconde `.git`, o `build` da raiz e `node_modules`; mostra `src/build`; pastas antes de arquivos; `collapsed` não desce na pasta; `targetDir` cai para `sourceDir` com tudo null; `isInside` recusa `../x`.
- `OpenTabsTest`: ida e volta de encode e decode; lixo dá lista vazia; `resolve("../fora")` é null; caminho com `\n` é pulado.
- `ProjectsTest`:
  - `createFile(p, src/util, "Foo.java")` gera `package util;`;
  - `createFile(p, raiz, "notas.md")` cria na raiz;
  - `createFile(p, raiz, "Foo.java")` cria em `src/Foo.java`;
  - `createFolder(p, raiz, "minha-pasta")` funciona;
  - `createFolder(p, src, "a.b")` cria `src/a/b`;
  - `createFolder(p, src, "class")` falha;
  - `createFolder(p, raiz, "a/b")` falha;
  - `create(dir, "Site", WEB)` cria `index.html`, `style.css` e `script.js` na raiz;
  - `buildRunCommand` contém `lib/*.jar`, `-cp "$CP"` duas vezes e nenhum `rm -rf build`.
- `RunnerTest`: `.html` aberto dá WEB; `.css` aberto dá WEB com `index.html`; `.js` com `index.html` e sem `package.json` dá WEB; com `package.json` dá JAVASCRIPT; projeto Web sem arquivo aberto dá WEB (não roda `script.js` no node); o comando contém `busybox-extras httpd -f -v -p 127.0.0.1:8080`; `webUrl` da raiz dá `http://127.0.0.1:8080/` e `pasta/minha página.html` dá `%20`.
- `LanguageTest`: `forFileName("a.css")` é WEB; `forRunnableFile("a.css")` é null; o `installSnippet` de WEB tem `busybox-extras`.
- `SyntaxTest`: em `<a href="x">`, `a` é KEYWORD, `href` é ATTRIBUTE e `"x"` é LITERAL; `<!-- c -->` é COMMENT; no CSS `color: red;` dá `color` ATTRIBUTE e `.btn` KEYWORD; no SQL `select` em minúsculas é KEYWORD, `-- c` é COMMENT e `'a;b'` é um LITERAL só.

---

## 5. Pacote C

### 5.1 Banco de dados (pedido 6)
`project/Database.java` (puro):

```java
public static final String SOCKET = "/run/mysqld/mysqld.sock";
public static final int PORT = 3306;
public static final String APP_USER = "app", APP_PASSWORD = "app", DEFAULT_DB = "teste";
public static final String SCRIPT_IN_LINUX = "/tmp/compilei/consulta.sql"; // gravado pelo Android em rootfs/tmp/compilei/
static final String SEP_COLUMN = "compilei_sep", SEP_VALUE = "--compilei--", AFFECTED = "compilei_afetadas";

public static String installCommand()
// install-snippet ("command -v mariadbd && command -v sqlite3", "mariadb mariadb-client sqlite",
//  "/tmp/apk-db.log", "> Instalando o MariaDB e o SQLite (só na primeira vez, cerca de 30 MB)...")
public static String startServerCommand()
public static String pingCommand()   // "mariadb-admin --socket=… -u root ping"
public static String setupUsersSql() // CREATE USER IF NOT EXISTS 'app'@'localhost' e 'app'@'127.0.0.1' IDENTIFIED BY 'app';
                                     // GRANT ALL PRIVILEGES ON *.* TO os dois WITH GRANT OPTION;
                                     // CREATE DATABASE IF NOT EXISTS teste; FLUSH PRIVILEGES;
public static String stopCommand()   // "mariadb-admin --socket=… -u root shutdown"
public static String mariaDbCommand(String database) // "mariadb --socket=… -u root --batch --column-names
                                     //  --default-character-set=utf8mb4 [--database='db'] < /tmp/compilei/consulta.sql"
public static String sqliteCommand(String linuxDbFile) // "sqlite3 -batch '<arq>' < /tmp/compilei/consulta.sql"
public static List<String> splitStatements(String sql) // respeita '…' "…" `…`, -- e # até o fim da linha, /* */
public static boolean isQuery(String stmt) // SELECT SHOW DESCRIBE DESC EXPLAIN WITH PRAGMA VALUES (sem diferenciar maiúsculas)
public static String mariaDbScript(String sql) // por comando: "SELECT '--compilei--' AS compilei_sep;\n<cmd>;\n"
                                               // e, se não é consulta, "SELECT ROW_COUNT() AS compilei_afetadas;\n"
public static String sqliteScript(String sql)  // ".headers on\n.mode tabs\n.nullvalue NULL\n.bail on\n"
                                               // + o mesmo esquema com "SELECT changes() AS compilei_afetadas;"
public static List<Result> parse(String output, boolean mariaDbEscapes)
public static String unescape(String field)    // \\0 \\b \\n \\r \\t \\\\ do modo batch
public static String quoteIdent(String name)   // `a``b`
public static String encodeHistory(List<String>) / List<String> decodeHistory(String) // separador \u0001, até 30
public static final class Result { public List<String> columns; public List<List<String>> rows;
    public String error; public long affected = -1; public boolean truncated; } // até 500 linhas
```

**Comando para ligar o servidor:**

```text
<install>mkdir -p /run/mysqld /var/lib/mysql && if [ ! -d /var/lib/mysql/mysql ]; then echo '> Criando o banco (só na primeira vez)...'; mariadb-install-db --user=root --datadir=/var/lib/mysql --skip-test-db > /tmp/mariadb-init.log 2>&1 || { cat /tmp/mariadb-init.log; exit 1; }; fi; echo '> Ligando o MariaDB...'; exec mariadbd --user=root --datadir=/var/lib/mysql --socket=/run/mysqld/mysqld.sock --bind-address=127.0.0.1 --port=3306 --skip-name-resolve --innodb-buffer-pool-size=32M --performance-schema=OFF
```

**`parse`:**
- Divide em linhas.
- Uma linha `compilei_sep` seguida de `--compilei--` abre um bloco novo.
- No bloco, a primeira linha é o cabeçalho (separado por tab) e as seguintes são as linhas de dados (com `unescape` se `mariaDbEscapes`).
- Se o bloco só tem a coluna `compilei_afetadas`, o valor vira `affected`.
- Linha que começa com `ERROR ` (MariaDB) ou com `Parse error`, `Runtime error` ou `Error:` (SQLite) vira `error` do bloco atual e o resto é ignorado.
- Bloco vazio vira `Result` sem colunas ("Nenhuma linha").
- Nas consultas do app, `NULL` aparece como o texto NULL. Limitação documentada: um texto escrito NULL aparece igual.

**`ui/DatabaseServer`** (singleton, segura o servidor fora da tela):
- `start(Context, Listener)` faz `linux.start(Database.startServerCommand())`. O processo já se registra no `LinuxService` e o "Parar tudo" o mata.
- Uma thread espera ficar pronto: `pingCommand` até 40 vezes, a cada 500 ms. Depois roda `linux.run("mariadb --socket=… -u root -e " + Git.quote(setupUsersSql()))` e chama `onReady`.
- Se o processo morre antes, chama `onFailed(últimas 30 linhas)`. Guarda até 20 KB do registro (`log()`).
- `stop()`: `linux.run(stopCommand())` numa thread; se em 10 s não acabar, `process.kill()`.
- `isRunning()`.

**`ui/DatabaseActivity`** (`activity_database.xml`, tudo em `?attr`):
1. **Cartão do servidor:** situação (`db_stopped`, `db_starting` ou `db_running`), botão Ligar/Desligar, "Como conectar" (diálogo `db_connect_help`) e "Ver registro".
2. **Fonte:** um `Spinner` com "MariaDB (servidor local)", os arquivos `*.db`, `*.sqlite` e `*.sqlite3` do projeto (`Projects.listFiles`) e "Novo arquivo SQLite…" (pede o nome, que precisa terminar em `.db`, e cria o arquivo vazio na raiz do projeto).
   - No MariaDB: um `Spinner` de bancos (`SHOW DATABASES`, vem selecionado `teste`) e uma linha rolável de chips com as tabelas (`SHOW TABLES`).
   - No SQLite: as tabelas vêm de `SELECT name FROM sqlite_master WHERE type='table' ORDER BY name`.
   - Tocar numa tabela preenche `SELECT * FROM <quoteIdent> LIMIT 100;` e executa.
3. **Editor:** `CodeEditor` de 150 dp, com `PocketScheme.create`, `new SyntaxLanguage(Syntax.forFileName("consulta.sql"))` e letra monoespaçada. Botões Executar (vira Parar durante a consulta), Histórico (`setItems` com as últimas 30; tocar preenche) e Limpar.
4. **Resultados:** `ScrollView` com um bloco por `Result`: título (`db_rows`, `db_affected`, `db_no_rows` ou o erro em `?attr/pdError`) e um `HorizontalScrollView` com um `TableLayout`. Cabeçalho em negrito sobre `?attr/pdSurface2`; células monoespaçadas de até 200 caracteres (com …); padding de 6 dp; borda `pdBorder`. Se passou de 500 linhas, aviso `db_truncated`.
5. **Executar:**
   - grava o script com `Database.mariaDbScript` ou `sqliteScript` em `new File(linux.getRootfs(), "tmp/compilei/consulta.sql")`;
   - `linux.start(installCommand() + mariaDbCommand(bancoSelecionado) /* ou sqliteCommand(linux.toLinuxPath(arquivo)) */)` juntando a saída;
   - no fim, `parse` e mostra os resultados;
   - consulta no MariaDB com o servidor parado: Toast `db_start_first`;
   - guarda no histórico (`SharedPreferences("db").putString("history", …)`).
6. **"Adicionar driver ao projeto"** (só com projeto): escolhe MariaDB/MySQL (JDBC) ou SQLite (JDBC) e chama `Drivers.download` numa thread, com Toast `db_driver_added` (que lembra que o Executar já põe `lib/*.jar` no classpath).
7. `extends BaseActivity`.

**`project/Drivers.java`** (puro, `HttpURLConnection`):
- `enum Driver { MARIADB("org/mariadb/jdbc/mariadb-java-client/3.5.1/mariadb-java-client-3.5.1.jar"), SQLITE("org/xerial/sqlite-jdbc/3.46.1.3/sqlite-jdbc-3.46.1.3.jar") }`;
- `static String url(Driver)` = `"https://repo1.maven.org/maven2/" + path`; `fileName(Driver)`;
- `static File download(File project, Driver d)`: cria `lib/`, baixa para `.part`, baixa `url + ".sha1"`, confere com `sha1Hex`, renomeia e devolve o arquivo. Se o `.jar` já existe, não baixa de novo;
- `static String sha1Hex(File)`.

Há versões mais novas (MariaDB 4.0.0, sqlite-jdbc 3.54.1.0). Ficam as versões conferidas; atualizar depois de testar.

**Texto de "Como conectar"** (`db_connect_help`, em `strings_db.xml`):
- servidor 127.0.0.1, porta 3306, usuário `app`, senha `app`, banco `teste`;
- Java: `jdbc:mariadb://127.0.0.1:3306/teste` (precisa do driver); SQLite em Java: `jdbc:sqlite:dados.db`;
- Python: `apk add py3-pymysql` e depois `pymysql.connect(host="127.0.0.1", user="app", password="app", database="teste")`; o SQLite já vem com o Python (`import sqlite3`);
- Node: `npm install mysql2` na pasta do projeto;
- **Banco na nuvem:** os programas do Linux têm internet. Use o host, a porta, o usuário e a senha que o provedor der (MySQL, PostgreSQL etc.) no lugar de 127.0.0.1. O app não guarda nada na nuvem.

**Strings (`strings_db.xml`):** `db_title` "Banco de dados"; `db_server` "Servidor MariaDB (compatível com MySQL)"; `db_stopped` "Parado"; `db_starting` "Ligando…"; `db_running` "Ligado em 127.0.0.1:3306"; `db_start` "Ligar"; `db_stop` "Desligar"; `db_connect` "Como conectar"; `db_connect_help` (texto acima); `db_log` "Ver registro"; `db_source_mariadb` "MariaDB (servidor local)"; `db_source_new_sqlite` "Novo arquivo SQLite…"; `db_new_sqlite_hint` "dados.db"; `db_run` "Executar"; `db_stop_query` "Parar"; `db_history` "Histórico"; `db_clear` "Limpar"; `db_rows` (plurals) "%d linha" / "%d linhas"; `db_affected` "Feito. Linhas afetadas: %1$d"; `db_no_rows` "Nenhuma linha"; `db_truncated` "Mostrando as primeiras 500 linhas."; `db_start_first` "Ligue o servidor antes."; `db_failed` "O servidor não ligou. Veja o registro."; `db_add_driver` "Adicionar driver ao projeto"; `db_driver_mariadb` "MariaDB/MySQL (JDBC)"; `db_driver_sqlite` "SQLite (JDBC)"; `db_driver_added` "Driver salvo em lib/%1$s. O Executar já usa os .jar de lib/."; `db_downloading` "Baixando o driver…".

### 5.2 Temas
- `values/attrs.xml` com os atributos da seção 1.
- `values/colors.xml`: as paletas, com os nomes `purple_*`, `green_*` e `light_*`. Os `pd_*` atuais continuam como a paleta roxa, para não quebrar referências antigas; depois que todos migrarem, o orquestrador apaga com grep.

| atributo | Roxo (escuro) | Verde (escuro) | Claro |
|---|---|---|---|
| pdBg | #121218 | #0F1720 | #F4F6F8 |
| pdSurface | #17171F | #17222E | #E6EAEE |
| pdSurface2 | #1F1F2A | #1E2B38 | #DCE2E8 |
| pdBorder | #2A2A38 | #2A3A4A | #C9D1D9 |
| pdSelected | #2C2A52 | #1B3A33 | #CDEFE0 |
| pdAccent | #7C6CF6 | #3DDC97 | #0B9A63 |
| pdAccentLight | #A79BFF | #7BE8B8 | #087A4E |
| pdOnAccent | #FFFFFF | #0F1720 | #FFFFFF |
| pdText | #E8E8EE | #E8EEF4 | #0F1720 |
| pdMuted | #9696A6 | #9AA7B5 | #5B6775 |
| pdFolder / pdFolderOther / pdJava / pdOk / pdError | mesmos de hoje | mesmos de hoje | #2F6FD6 / #B7791F / #CF222E / #1A7F37 / #CF222E |

- `values/themes.xml`:
  - `Theme.Compilei.Purple` (pai `Theme.MaterialComponents`) recebe os itens de hoje, mais os `pd*`;
  - `Theme.Compilei.Green` usa o mesmo pai, com a paleta verde;
  - `Theme.Compilei.Light` usa o pai `Theme.MaterialComponents.Light`, `actionBarTheme` `ThemeOverlay.MaterialComponents.ActionBar` e `android:windowLightStatusBar=true`;
  - os três têm variantes `.NoActionBar`;
  - os estilos `Widget.Linha.*`, `ActionBar` e `Dialog` passam a usar `?attr/pd*` em vez de `@color/pd_*`.
- `drawable/bg_*.xml` e `nav_indicator.xml`: as cores viram `?attr/pd*`.
- `ui/Themes.java`:
  - preferência `"settings"` com a chave `"theme"`;
  - `normalize(String)` devolve `"roxo"` para valor desconhecido;
  - `style(id, noActionBar)`;
  - `color()` usa `TypedValue` e `getTheme().resolveAttribute`;
  - `terminalColors()`: claro → `{#0F1720, #F4F6F8, #0B9A63}`; senão `{pdText, pdBg, pdAccent}`;
  - `choose()`: `setSingleChoiceItems` com `theme_purple`, `theme_green` e `theme_light`; grava e chama `onChanged`.
- `ui/BaseActivity`: no `onCreate`, guarda `Themes.current`, faz `setTheme(Themes.style(id, usesOwnTopBar()))` e depois `super.onCreate`. No `onResume`, se o tema mudou e `canRecreateForTheme()`, chama `recreate()`.
- `ui/PocketScheme.create(Context)`:
  - Claro: `new SchemeGitHub()` e depois `setColor` em seleção, cursor e busca com o verde #0B9A63;
  - Roxo: `new PocketScheme()`, como hoje;
  - Verde: `new PocketScheme()` com fundo #0F1720, linha atual #17222E, número de linha atual #E8EEF4 e seleção, alças e barra de rolagem pressionada em #3DDC97.

  O `applyDefault` roda dentro do construtor, então use `setColor` depois de criar, não campos.
- `MainActivity`, `ProjectsActivity` e `GitActivity` passam a estender `BaseActivity`, e os layouts delas são convertidos.
- `ProjectsActivity`: itens novos no `menu/projects.xml`: "Banco de dados" (abre a `DatabaseActivity` sem projeto) e "Tema" (`Themes.choose`, depois `recreate()`).
- `strings_theme.xml`: `theme_title` "Tema"; `theme_purple` "Roxo (escuro)"; `theme_green` "Verde (escuro)"; `theme_light` "Claro"; `action_theme` "Tema".
- Para trocar o destaque padrão para o verde da marca: é uma linha, o tema padrão em `Themes.normalize`.

### 5.3 Marca Compilei
- **Ícone do app:**
  - `ic_launcher_background.xml`: retângulo cheio #17222E;
  - `ic_launcher_foreground.xml`: vetor de 108x108 com o desenho do SVG de 120x120, escalado para a zona segura de 66 dp: `<group android:scaleX="0.55" android:scaleY="0.55" android:translateX="21" android:translateY="21">`. Dentro, o check `M30,62 L50,82 L90,36` (traço #3DDC97, largura 12, pontas e junções redondas, sem preenchimento) e a barra `M64,90 h26 a2,2 0 0 1 2,2 v4 a2,2 0 0 1 -2,2 h-26 a2,2 0 0 1 -2,-2 v-4 a2,2 0 0 1 2,-2 z` (#E8EEF4, equivale a rect x=62 y=90 w=30 h=8 rx=2);
  - `ic_launcher_monochrome.xml`: o mesmo desenho, tudo em #FFFFFFFF;
  - `mipmap-anydpi/ic_launcher.xml` e `ic_launcher_round.xml` apontam para os três;
  - apagar os `.webp` (minSdk 30 sempre usa o ícone adaptável).
- **`ic_logo.xml`** (barra do editor, 34 dp, viewport 120): quadrado arredondado `rx 28` em #17222E, o check e a barra.
- **`ic_notification.xml`:** silhueta em branco do check e da barra, sem o quadrado.
- **`MainActivity` / `activity_main.xml`:** em cima, o logo (72 dp) e a marca "compilei" em `TextView` 32 sp, `@font/space_grotesk` com `android:textFontWeight="700"`. A cor é `?attr/pdText`, e o "i" final fica #3DDC97 por `SpannableString` no Java.
  - A fonte vem de `https://github.com/google/fonts/raw/main/ofl/spacegrotesk/SpaceGrotesk%5Bwght%5D.ttf` (OFL-1.1), salva como `res/font/space_grotesk.ttf`. Conferir se baixa; se não, cair para `sans-serif-medium` em negrito e anotar.
- O `applicationId` e o pacote `com.example.linha` **ficam**: mudar apagaria os dados de quem já instalou. Registrar nos docs como decisão pendente antes da Play Store.

### 5.4 Publicação no GitHub (o dono faz o push)
- **`.gitignore` na raiz:** manter o que já tem e somar `*.apk`, `*.aab`, `*.jks`, `*.keystore`, `/.idea/` inteiro, `.kotlin/`, `/app/build/`, `/app/release/` e `captures/`. Na raiz hoje existe `PocketDev-0.8.0.apk`, que não deve ir para o repositório.
- **`README.md` na raiz:** em português, com um resumo curto em inglês no topo ("Compilei is an Android IDE…").
  - Conteúdo: o que faz; capturas (deixar espaço para elas); requisitos (Android 11+, arm64 ou x86_64); instalação pelo APK das Releases ou do Actions; como compilar (`./gradlew assembleDebug`); a estrutura; links para `docs/`; licenças de terceiros; o aviso "LICENSE: a definir pelo autor"; o autor.
- **`THIRD_PARTY_NOTICES.md`:**

| Componente | Licença | Observação |
|---|---|---|
| proot e o loader dele (binários do Termux) | GPL-2.0 | fonte: github.com/termux/proot e a receita em termux-packages; anotar o commit/versão usado |
| libtalloc (`libtalloc2.so`) | LGPL-3.0-or-later | fonte: talloc.samba.org |
| libandroid-shmem | conferir no repositório termux/libandroid-shmem | |
| terminal-view e terminal-emulator (Termux) | Apache-2.0 | as bibliotecas, não o app Termux, que é GPL-3.0 |
| Sora Editor | LGPL-2.1 | |
| Apache Commons Compress | Apache-2.0 | |
| AndroidX e Material Components | Apache-2.0 | |
| Space Grotesk | OFL-1.1 | |

  Baixados em tempo de execução, sem ir no APK: Alpine Linux (licenças dos pacotes), OpenJDK (GPL-2.0 com Classpath Exception), MariaDB (GPL-2.0), Claude Code (termos da Anthropic, proprietário), Gemini CLI (Apache-2.0), Codex (Apache-2.0), OpenCode (MIT), drivers JDBC (MariaDB LGPL-2.1, sqlite-jdbc Apache-2.0), salvos no projeto do usuário.
- **`.github/workflows/build.yml`:**
  - roda em `push` e `pull_request` para `main`, e em `workflow_dispatch`; `runs-on: ubuntu-latest`;
  - passos: `actions/checkout@v4`; `actions/setup-java@v4` (temurin 21); `android-actions/setup-android@v3`; `gradle/actions/setup-gradle@v4`; `chmod +x gradlew`; `./gradlew testDebugUnitTest assembleDebug`;
  - `actions/upload-artifact@v4` com `name: compilei-debug` e `path: app/build/outputs/apk/debug/*.apk`; também os relatórios de teste quando falhar (`if: failure()`, `app/build/reports/tests/`).
- **LICENSE:** não criar. No README, uma nota de que o autor precisa escolher.
  - O APK leva binários GPL-2.0 (proot) como programas separados, o que é agregação, então isso não obriga a licença do app. Mesmo assim é preciso publicar ou apontar o código-fonte do proot.
  - Opções compatíveis: GPL-3.0-or-later (a mais simples e coerente com o proot e o Termux) ou Apache-2.0/MIT para o código do app, mantendo os avisos de terceiros.

### 5.5 Testes do C
- `DatabaseTest`:
  - `splitStatements("select 1; insert into t values ('a;b'); -- x;\n/* ; */ select 2")` dá 3 comandos;
  - `mariaDbScript` tem o separador antes de cada comando e `ROW_COUNT()` só depois do `insert`;
  - `parse` com uma saída real de batch: separador, `id\tnome`, `1\tAna\\nSilva` → 1 coluna-linha com "Ana\nSilva"; `NULL` → "NULL";
  - bloco `compilei_afetadas`/`1` vira `affected == 1`;
  - `ERROR 1064 (42000) at line 3: …` vira `error`;
  - um bloco vazio;
  - `sqlite` com `Parse error near line 2` vira erro;
  - `quoteIdent("a`b")` dá `` `a``b` ``;
  - `isQuery("  with x as …")` é true;
  - ida e volta do histórico, com o corte em 30;
  - `startServerCommand` contém `--bind-address=127.0.0.1` e `mariadb-install-db`;
  - `setupUsersSql` contém `'app'@'127.0.0.1'`.
- `DriversTest`: as URLs terminam em `.jar` e começam com `https://repo1.maven.org/maven2/`; `fileName`; `sha1Hex` de um arquivo com "abc" dá `a9993e364706816aba3e25717850c26c9cd0d89d`.
- `ThemesTest`: `normalize(null)` e `normalize("xyz")` dão `"roxo"`; `normalize("claro")` dá `"claro"`.

---

## 6. Riscos e o que conferir no emulador
1. **Sessão PTY e proot:**
   - `-b /dev` já leva o `/dev/pts`;
   - o Ctrl+C e o redimensionamento passam pelo PTY de verdade;
   - conferir no emulador: `vim`, `nano`, `top`, as cores do `ls`, girar a tela durante o `vim`, e o "Parar tudo" matando a sessão (`killTree` do pid da sessão).
2. **`TerminalSession` fora da thread principal quebra** (o `Handler()` usa o Looper de quem cria). Criar sempre no `onCreate` ou na thread de UI.
3. **Cores globais do Termux:** `TerminalColors.COLOR_SCHEME` vale para todas as sessões. No tema Claro, alguns programas podem escrever texto claro sobre o fundo claro; aceitável nesta versão.
4. **OpenCode:** não foi testado no app. O instalador do npm escolhe o binário musl; no emulador x86_64 sem AVX2 pode precisar do build `baseline-musl`. Se `opencode --version` falhar, marcar como "experimental" no cartão.
5. **Login dos CLIs:** depende de copiar e colar no terminal. O "Abrir link" acha a URL no texto mesmo quebrada em várias linhas (`getTranscriptTextWithFullLinesJoined`). Falta testar com contas reais (Claude, Google, ChatGPT).
6. **MariaDB no proot:** o "Parar tudo" usa SIGKILL, e o InnoDB faz a recuperação na próxima vez que liga. É mais lento, mas não perde o que já foi confirmado. Memória: `innodb-buffer-pool-size=32M`.
7. **Saída do SQLite:** no modo `tabs` o SQLite não escapa tab nem quebra de linha dentro dos valores. Documentado. O MariaDB escapa (sem `--raw`).
8. **`busybox-extras httpd`:** confirmar no emulador que `busybox-extras httpd` existe (`busybox-extras --list | grep httpd`). Se não existir, trocar o comando por `python3 -m http.server 8080 --bind 127.0.0.1` com o `installSnippet` do Python.
9. **Sem TLS para 127.0.0.1:** sem o `network_security_config`, a WebView mostra `ERR_CLEARTEXT_NOT_PERMITTED` (targetSdk 28 bloqueia por padrão).
10. **sqlite-jdbc no Alpine (musl):** a biblioteca traz binários nativos `Linux-Musl`; conferir com um programa Java de exemplo.
11. **Sessões que ficam abertas:** com elas, a notificação "1 processo rodando" continua depois de sair do terminal. É de propósito; o aviso aparece uma vez.
12. **Troca de tema com `recreate()`:** no editor só acontece sem programa rodando. As abas voltam pelo `OpenTabs`.
13. **`gradle.properties`** tem `org.gradle.configuration-cache=true.`, com um ponto no fim. O dono decide se corrige para `true`.
14. **Ordem de integração:** o app só compila com os três pacotes. Se faltar recurso (`R.attr.pd*`, `ic_ai`, `ic_logo`), confira a seção 1 antes de criar algo duplicado.

---

## 7. Documentação (pacote C)
- **Em tudo:** PocketDev vira **Compilei** em `docs/*.md` e no README. A pasta do projeto continua `Linha` e o pacote continua `com.example.linha`.
- **`README.md` (docs):**
  - status 0.9.0 com o número de testes (contar ao terminar);
  - lista nova: terminal de verdade, assistentes de IA, banco de dados, Web, touchpad, temas;
  - tirar das limitações "o terminal não tem pseudo-terminal";
  - fase 1 (GitHub Actions): workflow escrito, falta rodar no GitHub.
- **`requirements.md`** (versão 0.9.0):
  - RF12 vira "Terminal com pseudo-terminal real: cores, vim/nano/top, teclas extras, copiar e colar, zoom";
  - RF13 vira "Assistentes de IA (Claude Code, Gemini CLI, Codex, OpenCode) no terminal, com login pela própria ferramenta" ⚠️;
  - RF16 ⚠️ (workflow escrito, não rodado);
  - novas: RF18 "Árvore do projeto inteiro; criar arquivo/pasta na pasta escolhida; abas lembradas"; RF19 "Tela virtual com touchpad (cursor próprio, cliques, arrastar, rolagem)"; RF20 "Atalho sempre visível para a Tela e a Página"; RF21 "Servidor MariaDB local, SQLite, editor de SQL com resultados em grade e histórico; drivers JDBC em lib/"; RF22 "Projetos Web com servidor local e pré-visualização"; RF23 "Temas Roxo, Verde e Claro";
  - fora do escopo: tirar "editores de tela cheia"; acrescentar "Banco na nuvem gerenciado pelo app (os programas se conectam direto)" e "PostgreSQL local (dá para fazer à mão com apk add postgresql)".
- **`decisions.md`:**
  - 020 vira **substituída por 026**; 021 e 022 viram **substituídas por 027**; 011 vira **aceita**; 014 ganha uma atualização apontando para a 032; 018 ganha uma atualização apontando para a 029;
  - entradas novas:
    - **026** — Terminal de verdade com a biblioteca do Termux (JitPack v0.118.1, Apache-2.0; PTY nativo do `libtermux.so`; o proot é iniciado direto; `TERM=xterm-256color`; sessões vivas fora da tela, registradas no serviço por `Stoppable`; preço: dependência do JitPack);
    - **027** — Assistentes de IA dentro do terminal (por quê: o modo `-p` bloqueava comandos e não tinha streaming; a interface original de cada CLI funciona como no computador; versões fixas; chaves opcionais em `/root/.compilei/ia.env`, permissão 600; o login por `setup-token` com `script` sai);
    - **028** — Árvore a partir da raiz e abas lembradas;
    - **029** — Mouse em modo touchpad;
    - **030** — Banco de dados local (MariaDB por ser compatível com MySQL e estar no Alpine; usuário `app`/`app` só em 127.0.0.1; consultas pelo cliente do Linux com saída em TSV e separadores; banco na nuvem fica com o programa do usuário);
    - **031** — Projetos Web (busybox-extras httpd na porta 8080; WebView; configuração de rede para 127.0.0.1);
    - **032** — Nome Compilei e logo (o `applicationId` fica; trocar antes da Play Store);
    - **033** — Temas por atributos;
    - **034** — Publicação (CI, avisos de terceiros, LICENSE pendente).
- **`architecture.md`:**
  - no diagrama: `TerminalActivity` (TerminalView + PTY), `AssistantsActivity`, `DatabaseActivity`/`DatabaseServer`;
  - `ProotEnvironment.ptyCommand`; `TerminalSessions`; `Stoppable`;
  - pacote `project` ganha `Assistants`, `Database`, `Drivers`, `ProjectTree`, `OpenTabs`, `TerminalLinks`; pacote `vnc` ganha `Touchpad` e `ScreenWatch`;
  - arquivos novos no celular: `alpine/etc/profile.d/compilei.sh`, `alpine/root/.compilei/ia.env`, `alpine/var/lib/mysql`, `shared_prefs/tabs.xml`, `shared_prefs/db.xml`;
  - novos fluxos "Abrir assistente" e "Consulta SQL".
- **`setup.md`, seção nova "O Linux do app: Alpine":**
  - **Por que Alpine** e não Ubuntu ou Fedora: é pequeno (alguns MB), sobe rápido no proot e tem o OpenJDK (decisão 005).
  - **Instalar programas:** `apk add <pacote>`, `apk search <nome>`, `apk del <pacote>`; buscar em pkgs.alpinelinux.org (ramo v3.24). Exemplos: `apk add vim nano htop bash`, `apk add py3-pymysql`, `apk add postgresql-client`.
  - **musl:** o Alpine usa a musl e não a glibc. Programas compilados só para glibc podem não rodar; tente o pacote do Alpine, a versão "musl" do programa ou `apk add gcompat` (nem sempre funciona).
  - **Tabela de primeiro uso:** Node.js e npm com os CLIs (cerca de 60 MB), MariaDB e SQLite (cerca de 30 MB), servidor Web (menos de 1 MB).
  - **Problemas comuns:** "login do assistente pede navegador" (use ⋮ → Abrir link e cole o código com toque longo → Colar); "a notificação continua depois de sair do terminal" (⋮ → Encerrar sessão ou `exit`); "a página não abre" (confira se o Executar está rodando).

---

## 8. Limpeza final (orquestrador, depois de juntar os pacotes)
- `grep -rn "R.color.pd_\|@color/pd_\|ClaudeActivity\|claude_\|Theme.Linha"` em `app/src/main`. Corrigir os que sobrarem e apagar de `colors.xml` os `pd_*` sem uso.
- Rodar `./gradlew testDebugUnitTest assembleDebug lint`.
- No emulador:
  - terminal: vim, cores, girar a tela e "Parar tudo";
  - instalar e abrir o Gemini CLI;
  - projeto Java com `README.md` na raiz aparecendo na árvore e abas que voltam depois de reabrir;
  - programa Swing: esconder a tela, voltar pelo chip "Tela", touchpad;
  - MariaDB: ligar, `CREATE TABLE`/`INSERT`/`SELECT`, e um programa Java com o driver;
  - projeto Web com pré-visualização;
  - os três temas;
  - ícone e notificação.

### Critical Files for Implementation
- /home/jean/AndroidStudioProjects/Linha/app/src/main/java/com/example/linha/linux/ProotEnvironment.java
- /home/jean/AndroidStudioProjects/Linha/app/src/main/java/com/example/linha/ui/TerminalActivity.java
- /home/jean/AndroidStudioProjects/Linha/app/src/main/java/com/example/linha/ui/EditorActivity.java
- /home/jean/AndroidStudioProjects/Linha/app/src/main/java/com/example/linha/project/Projects.java
- /home/jean/AndroidStudioProjects/Linha/app/src/main/java/com/example/linha/vnc/VncView.java
