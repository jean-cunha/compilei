# Plano 0.8.0 — várias linguagens e correções verificadas

Plano de trabalho (feito pelo Opus) entregue aos agentes de código. Fonte compila como Java 11: sem text blocks, records ou `switch ->`. Todo texto de interface e comentário em português do Brasil, simples e curto.

**Não tocar** (outra frente já editou): `LinuxService.java`, `ServiceState.java`, `TerminalActivity.java`, `MainActivity.java`, `Scrolls.java` e as linhas `Scrolls.scrollToBottom` em `EditorActivity.appendConsole`, `ClaudeActivity.append` e `GitActivity.appendOutput`. Releia cada arquivo antes de editar.

---

## 1. Várias linguagens

### 1.1 `project/Language.java` (novo, enum, sem Android)

```java
public enum Language {
    JAVA("Java", new String[]{"java"}, new String[0]),
    PYTHON("Python", new String[]{"py"}, new String[]{"pyw"}),
    C("C", new String[]{"c"}, new String[]{"h"}),
    CPP("C++", new String[]{"cpp","cc","cxx"}, new String[]{"hpp","hh"}),
    JAVASCRIPT("JavaScript", new String[]{"js","mjs","cjs"}, new String[0]),
    GO("Go", new String[]{"go"}, new String[0]),
    LUA("Lua", new String[]{"lua"}, new String[0]),
    SHELL("Shell", new String[]{"sh"}, new String[0]);
```

| Método | O que faz |
|---|---|
| `final String label` | Texto da barra de status e do diálogo de novo projeto |
| `static Language forFileName(String name)` | Qualquer extensão conhecida (inclusive `.h`, `.hpp`), sem diferenciar maiúsculas; `null` se desconhecida |
| `static Language forRunnableFile(String name)` | Só extensões executáveis (primeira lista) |
| `boolean needsMain()` | `true` para JAVA, C, CPP, GO |
| `boolean compiles()` | `true` para JAVA, C, CPP, GO |
| `boolean hasMain(String code)` | Aplica o padrão em `stripComments(code)` |
| `static String stripComments(String code)` | `replaceAll("(?s)/\\*.*?\\*/", " ")` e depois `replaceAll("//[^\n]*", "")` |
| `String entryFileName()` | `Main.java`, `main.py`, `main.c`, `main.cpp`, `index.js`, `main.go`, `main.lua`, `main.sh` |
| `String template()` | Exemplo com entrada pelo teclado |
| `String installSnippet()` | Trecho de shell que instala na 1ª vez (`""` para JAVA e SHELL) |
| `int countErrors(CharSequence output)` | Conta erros na saída |
| `public static final String[] ENTRY_NAMES` | `{"main.py","main.c","main.cpp","index.js","main.js","main.go","main.lua","main.sh"}` |

Padrões de main: JAVA `static\s+(public\s+)?void\s+main\s*\(`; C/CPP `\b(?:int|void)\s+main\s*\(`; GO `(?m)^\s*func\s+main\s*\(\s*\)`.

Instalação:

```java
"if ! { " + check + "; } > /dev/null 2>&1; then "
 + "echo " + Git.quote(message) + "; "
 + "{ apk add --no-progress " + pkgs + " > " + log + " 2>&1 "
 + "|| { apk update > " + log + " 2>&1 && apk add --no-progress " + pkgs + " >> " + log + " 2>&1; }; } "
 + "|| { cat " + log + "; exit 1; }; fi; "
```

| Linguagem | check | pacotes | log | mensagem |
|---|---|---|---|---|
| PYTHON | `command -v python3` | `python3` | `/tmp/apk-python.log` | `> Instalando Python (só na primeira vez)...` |
| C | `command -v gcc && [ -e /usr/include/stdio.h ]` | `gcc musl-dev` | `/tmp/apk-c.log` | `> Instalando o compilador C (só na primeira vez)...` |
| CPP | `command -v g++ && [ -e /usr/include/stdio.h ]` | `g++ musl-dev` | `/tmp/apk-cpp.log` | `> Instalando o compilador C++ (só na primeira vez)...` |
| JAVASCRIPT | `command -v node` | `nodejs` | `/tmp/apk-node.log` | `> Instalando o Node.js (só na primeira vez)...` |
| GO | `command -v go` | `go` | `/tmp/apk-go.log` | `> Instalando o Go (só na primeira vez, é grande e pode demorar)...` |
| LUA | `command -v lua5.4` | `lua5.4` | `/tmp/apk-lua.log` | `> Instalando o Lua (só na primeira vez)...` |

Regex de erros (`countErrors` soma):
- JAVA: `(?m)^.+\.java:\d+: error:` (sai de `EditorActivity.JAVAC_ERROR`).
- C/CPP: `(?m)^[^\s:][^:\n]*:\d+:\d+: (?:fatal )?error:` mais `(?m): (?:undefined reference to|multiple definition of) `.
- PYTHON: só se a saída tiver `(?m)^\s*File "[^"]+", line \d+`; aí conta `(?m)^(?:[A-Za-z_][\w.]*)?(?:Error|Exception)(?::.*)?$`.
- JAVASCRIPT: `(?m)^(?:[A-Za-z_$][\w$]*)?(?:Error|Exception)\b[^\n]*\n\s+at `.
- GO: `(?m)^\S+\.go:\d+:\d+: ` mais `(?m)^panic: `.
- LUA: `(?m)^lua5\.4: [^\n:]+:\d+: `.
- SHELL: `(?m)^[^\n:]+: line \d+: `.

Modelos (concatenação de strings, em português, com entrada pelo teclado):
- JAVA: o `MAIN_TEMPLATE` atual de `Projects` vem para cá.
- PYTHON: `nome = input("Qual é o seu nome? ")` / `print(f"Olá, {nome}!")`.
- C: `#include <stdio.h>`, `<string.h>`; `char nome[100]`; `printf("Qual é o seu nome? ")`; `fgets`; `nome[strcspn(nome, "\n")] = '\0'`; `printf("Olá, %s!\n", nome)`.
- CPP: `<iostream>`, `<string>`; `std::getline(std::cin, nome)`; `std::cout << "Olá, " << nome << "!" << std::endl`.
- JAVASCRIPT: `readline.createInterface({ input: process.stdin, output: process.stdout })`; `rl.question("Qual é o seu nome? ", (nome) => { console.log(`Olá, ${nome}!`); rl.close(); })`.
- GO: `package main`; `bufio`, `fmt`, `os`, `strings`; `fmt.Print`; `bufio.NewReader(os.Stdin).ReadString('\n')`; `fmt.Printf("Olá, %s!\n", strings.TrimSpace(nome))`.
- LUA: `io.write("Qual é o seu nome? ")`; `local nome = io.read("l")`; `print("Olá, " .. (nome or "") .. "!")`.
- SHELL: `#!/bin/sh`; `printf "Qual é o seu nome? "`; `read nome`; `echo "Olá, $nome!"`.

### 1.2 `project/Runner.java` (novo)

```java
public final class Runner {
    public static final class Target {
        public final Language language;
        public final File entry;
        public final String mainClass; // só Java
    }
    public static Target find(File project, File open) throws IOException
    public static String buildCommand(File project, String linuxProjectPath, Target t,
                                      int maxMemoryMb, String screenSize) throws IOException
    public static String buildDir(File project)                // "/tmp/pocketdev/" + project.getName()
    static String relativePath(File project, File file)        // relativo, com "/"
    static List<File> filesToCompile(File project, Target t) throws IOException
}
```

`find`:
1. Arquivo aberto: `lang = Language.forRunnableFile(open.getName())`.
   - JAVA: `File m = Projects.findMainFile(project, open)`; se não null, Target Java com `Projects.mainClassOf(m)`; senão vai ao passo 3.
   - Outra: se não precisa de main ou o arquivo tem main, devolve o aberto. Senão, o primeiro arquivo da mesma linguagem com main (nome convencional primeiro). Se nenhum, devolve o aberto (o compilador explica).
2. Sem arquivo executável aberto: se houver `.java` com main, Java.
3. Nomes convencionais `ENTRY_NAMES` em `Projects.sourceDir(project)` e depois na raiz.
4. Primeiro arquivo executável (ordem de caminho) que não seja Java (os que precisam de main têm de ter).
5. Senão `null`.

Listar com novo `Projects.listFiles(File dir, List<File> out)`: pula nomes que começam com `.` e `node_modules`; para em 2000 arquivos.

`filesToCompile`: C/CPP: entrada + todos da mesma linguagem (extensões executáveis) sem main. GO: entrada + `.go` da mesma pasta sem `func main`, menos `*_test.go`.

Comandos (tudo do usuário com `Git.quote`; `rel` = relativo à raiz do projeto). Começo comum (menos Java):

```text
<installSnippet>cd 'P' && B='/tmp/pocketdev/P' && rm -rf "$B" && mkdir -p "$B" && 
```

- PYTHON: `echo '> Executando main.py' && echo && exec python3 -u 'main.py'`
- JAVASCRIPT: `... exec node 'index.js'`
- LUA: `... exec lua5.4 -e 'io.stdout:setvbuf("no")' 'main.lua'`
- SHELL: `... exec sh 'main.sh'`
- C/CPP (saída sem buffer):
  ```text
  printf '%s\n' '#include <stdio.h>' 'static void __attribute__((constructor)) pocketdev_sem_buffer(void) { setvbuf(stdout, 0, _IONBF, 0); }' > "$B/sem_buffer.c" && echo '> Compilando...' && gcc -o "$B/programa" 'main.c' 'util.c' "$B/sem_buffer.c" -lm && echo '> Executando main.c' && echo && exec "$B/programa"
  ```
  CPP: `g++` em vez de `gcc`, sem `-lm`.
- GO:
  ```text
  export GOCACHE=/root/.cache/go-build GOTMPDIR="$B/tmp" GOTOOLCHAIN=local GOFLAGS=-buildvcs=false && mkdir -p "$B/tmp" /root/.cache/go-build && echo '> Compilando...' && go build -o "$B/programa" 'main.go' ... && echo '> Executando main.go' && echo && exec "$B/programa"
  ```
- JAVA: delega para `Projects.buildRunCommand` (corrigido, seção 2).
- `-Xmx` só Java; sem `ulimit -v`.

### 1.3 `Projects.java`

- `create(File projectsDir, String name, Language lang)`: JAVA como hoje (`src/Main.java`); outras: pasta + `lang.entryFileName()` com `lang.template()` na raiz, sem `src/`. `create(dir, name)` chama com JAVA.
- `findMainFile(File project, File preferred)` e `mainClassOf(File javaFile)`; `findMainClass` usa os dois e continua público. Main detectado com `Language.stripComments` (A10).
- `createFile(File project, String input)`:
  1. vazio ou com `/` ou `\`: erro `"Use só o nome do arquivo, sem barras."`
  2. termina em `.java`: `createClass(project, sem ".java")` (A4).
  3. sem ponto: se o projeto tem `.java`, cria classe; senão erro `"Coloque a extensão no nome, por exemplo utils.py."`
  4. extensão conhecida (`Language.forFileName != null` ou `txt md json csv xml html htm css yml yaml toml ini cfg properties sql`): valida `SAFE_FILE_NAME = [A-Za-z0-9_][A-Za-z0-9_.+-]{0,99}`; cria em `sourceDir(project)`; conteúdo: modelo da linguagem se o nome está em `ENTRY_NAMES`, `"#!/bin/sh\n\n"` para `.sh`, vazio nos outros.
  5. outro caso: `createClass` (ex.: `util.Calculadora`).
- `JAVA_KEYWORDS` (palavras-chave + `true false null var`): recusar em `createClass`, `createPackage` e `rename` de `.java`: `"Nome reservado do Java: " + parte`.
- `rename(File file, String newName)` (A3): barras = inválido; `wasJava = file.isFile() && termina .java`; se wasJava e sem ponto, acrescenta `.java`; `java = file.isFile() && newName termina .java`. Pasta: `SAFE_FILE_NAME`, e se tiver `.java` dentro também identificador Java não reservado. `.java`: base identificador e não reservada. Outros: `SAFE_FILE_NAME`. Só troca nome da classe no código quando `wasJava && java`.
- A1: `renameClassDeclaration` vira `public static String renameClassInCode(String code, String oldName, String newName)` = `code.replaceAll("(?<![\\w$])" + Pattern.quote(oldName) + "(?![\\w$])", Matcher.quoteReplacement(newName))`. Javadoc avisa que troca também em comentários e textos.
- B8: `public static boolean isEditableText(File file) throws IOException`: false se > 1.000.000 bytes ou byte 0 nos primeiros 8 KB.

### 1.4 Executar (`EditorActivity`)

- `run()`: `Runner.Target t = Runner.find(project, arquivoAberto)`; null → Toast `R.string.no_main`. Guarda `runningLanguage`. `gui = t.language == Language.JAVA && Projects.usesGui(project)`. `process = null` antes de esperar a tela.
- `launch(Runner.Target t, String screenSize)` usa `Runner.buildCommand`; IOException vai para o console.
- `onProgramExit`: `errors = runningLanguage.countErrors(console)`; se 0 e não interrompido e `exitCode != 0` e `runningLanguage.compiles()` e console sem `"> Executando"`: `setStatus(ic_error_circle, getString(R.string.status_failed))`. Remove `countCompileErrors` (teste vai para `LanguageTest`).
- `onCreate`: abre `Runner.find(project, null).entry` se houver; senão o primeiro arquivo da árvore que `isEditableText` aceite.

### 1.5 Interface

- `ProjectsActivity`: `fabNew` → `AlertDialog.setTitle(R.string.project_language).setItems(rótulos de Language.values())` → `Dialogs.askText(... R.string.project_new ...)` → `Projects.create(projectsDir, name, lang)`.
- `EditorActivity`: `askNewClass()` vira `askNewFile()` (título `R.string.new_file_title`, dica `R.string.new_file_hint`, `Projects.createFile`). Renomear continua preenchendo o nome inteiro nos não Java.
- Barra de status: `Language l = Language.forFileName(name)`; `l != null ? l.label : getString(R.string.language_text)`; sem arquivo (em `updateEmptyState`) fica vazia (A15). Tirar `android:text="@string/language_java"` de `part_status_bar.xml`.
- Ícones: `.java` → `ic_java`; outra linguagem conhecida → `ic_code` com tint `pd_accent_light`; resto → `ic_file`. Nas abas e na árvore.
- Linguagem do editor em `showFile`: JAVA `new JavaLanguage()`; `Syntax.forFileName(name) != null` → `new SyntaxLanguage(syntax)`; senão `new EmptyLanguage()`.
- `SYMBOLS`/`SYMBOL_INSERTS`: acrescentar `#` e `$`.

### 1.6 Destaque de sintaxe próprio (pacote B)

- `project/Syntax.java` (sem Android):
  - `public static final int KEYWORD = 1, COMMENT = 2, LITERAL = 3;`
  - `public interface Sink { void token(int line, int startColumn, int endColumn, int kind); }`
  - `public static Syntax forFileName(String fileName)`: null para `.java` e desconhecidas; mesmas extensões de `Language` (cópia própria da tabela).
  - `public void scan(CharSequence text, Sink sink)`: tokens nunca passam de uma linha (multilinha sai em pedaços por linha, em ordem).
  - Regras em ordem: (1) comentário de bloco (`/* */` em C, C++, JS, Go; `--[[ ]]` Lua); (2) comentário de linha (`//`; `#` em Python e sh só no começo da linha ou depois de espaço; `--` Lua); (3) diretiva C/C++: `#` com só espaços antes + palavra seguinte = KEYWORD; (4) `"""`/`'''` Python (multilinha); (5) crase JS/Go (multilinha, escape `\`); (6) aspas simples/duplas (até o fecho sem escape ou fim da linha); (7) número (dígito sem letra antes, depois `[0-9A-Za-z_.]*`) = LITERAL; (8) identificador `[A-Za-z_][A-Za-z0-9_]*` nas palavras-chave = KEYWORD.
  - Palavras-chave:
    - Python: `False None True and as assert async await break class continue def del elif else except finally for from global if import in is lambda nonlocal not or pass raise return try while with yield match case`
    - C: `auto break case char const continue default do double else enum extern float for goto if inline int long register restrict return short signed sizeof static struct switch typedef union unsigned void volatile while bool true false NULL`
    - C++: as do C + `class namespace template typename public private protected virtual override new delete this using try catch throw nullptr operator friend explicit constexpr noexcept static_cast const_cast dynamic_cast reinterpret_cast`
    - JS: `break case catch class const continue debugger default delete do else export extends finally for function if import in instanceof let new return super switch this throw try typeof var void while with yield async await of true false null undefined`
    - Go: `break case chan const continue default defer else fallthrough for func go goto if import interface map package range return select struct switch type var true false nil iota int string bool float64 byte rune error`
    - Lua: `and break do else elseif end false for function goto if in local nil not or repeat return then true until while`
    - sh: `if then else elif fi case esac for while until do done in function return exit echo read local export`
- `ui/SyntaxLanguage.java`: `final class SyntaxLanguage extends EmptyLanguage`, construtor `SyntaxLanguage(Syntax syntax)`. Sobrescreve `getAnalyzeManager()` devolvendo uma `SimpleAnalyzeManager<Void>` interna, e `destroy()` (destrói o manager e `super.destroy()`).
  - `analyze(text, delegate)`: `MappedSpans.Builder b = new MappedSpans.Builder()`; span pendente `(line, col, style)`: `put` na mesma linha e coluna substitui o pendente; senão grava o pendente com `b.add(line, SpanFactory.obtain(col, style))` e guarda o novo. Começa `put(0, 0, NORMAL)`; por token: `put(line, start, estilo)` e `put(line, end, NORMAL)`; para se `delegate.isCancelled()`; no fim grava o pendente, `b.determine(numeroDeLinhas - 1)`, `return new Styles(b.build())`.
  - Estilos: NORMAL `TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL)`; KEYWORD `makeStyle(KEYWORD, 0, true, false, false)`; COMMENT `makeStyle(COMMENT, 0, false, true, false)`; LITERAL `makeStyle(LITERAL)`.
  - API conferida com javap no Sora 0.24.7: `EmptyLanguage.getAnalyzeManager()` sobrescrevível; `SimpleAnalyzeManager<V>` com `protected abstract Styles analyze(StringBuilder, SimpleAnalyzeManager<V>.Delegate<V>)`; `Delegate.isCancelled()`; `MappedSpans.Builder.add(int, Span)`, `determine(int)`, `build()`; `SpanFactory.obtain(int col, long style)`; `TextStyle.makeStyle(int fg, int bg, boolean bold, boolean italic, boolean strike)`. Confira os nomes de pacote com `javap` no jar `~/.gradle/caches/9.6.0/transforms/902d5d726b0be35e0bf439c8859fea7e/transformed/editor-0.24.7/jars/classes.jar`.

---

## 2. Correções

### Pacote A

| # | Bug | Correção |
|---|---|---|
| A1 | `renameClassDeclaration` não troca construtores (o teste exige isso) | `renameClassInCode` (1.3) e teste atualizado |
| A5 | `buildRunCommand`: `rm -rf build` na raiz sem `src/` | Saída em `B=Git.quote(Runner.buildDir(project))`, classes em `"$B/classes"`; nunca apagar `build` do projeto |
| A8/A9 | `cd` e `mainClass` sem aspas; `@build/fontes.txt` quebra com espaço | `cd Git.quote(path)`; `find <src> -name '*.java' -not -path './build/*' \| sed 's/.*/"&"/' > "$B/fontes.txt"`; `javac -encoding UTF-8 -d "$B/classes" @"$B/fontes.txt"`; `echo Git.quote("> Executando " + mainClass)`; `-cp "$B/classes" Git.quote(mainClass)` |
| A3 | `rename` exige identificador Java em qualquer arquivo | Regras de 1.3 |
| A4 | `Foo.java` vira pacote+classe `java`; palavras reservadas aceitas | `createFile` e `JAVA_KEYWORDS` |
| A2 | Parar durante a espera da tela não faz nada e o programa começa mesmo assim | `fabRun`: se `running`, `stop()`: se `process != null && process.isAlive()`, `kill()`; senão `running = false`, esconde `screenPanel`, `appendConsole(getString(R.string.console_killed))`, `consoleTitle = R.string.console`, `updateRunButton()`, `setStatusOk()`. No `onPreDraw`: `if (!running) return true;` antes do `launch` |
| (a) | Teclado não detectado (insets no targetSdk 28) | `setUpKeyboardWatcher`: trocar ViewCompat por `getViewTreeObserver().addOnGlobalLayoutListener` com `getWindowVisibleDisplayFrame(r)`; `static boolean isKeyboardVisible(int rootH, int visibleBottom) { return rootH > 0 && rootH - visibleBottom > rootH * 0.15f; }`. Remover listener de insets e imports |
| (b) | Contador da busca adiantado/atrasado | `private void searchStep(boolean forward)`: `gotoNext()`/`gotoPrevious()` e depois `editor.post(() -> { updateSearchCount(); updateCursor(); })`. Botões e Enter usam ele; Enter só com `event == null \|\| event.getAction() == KeyEvent.ACTION_DOWN`. Índice < 0 mostra `getString(R.string.search_total, total)` |
| (c) | Barra lateral deitada: itens de 76 dp não cabem | `static int navItemDp(int screenHeightDp, int items) { int each = (screenHeightDp - 56 - 24 - 12) / items - 8; return Math.max(40, Math.min(76, each)); }`; em `buildNav` (modo largo) usar essa altura e esconder o rótulo abaixo de 56 dp; `onConfigurationChanged`: `else if (wide) buildNav();` |
| B8 | `openFile` lê binário/enorme | `if (!Projects.isEditableText(file)) { Toast R.string.file_not_text; return; }` |
| A10 | main em comentário | `stripComments` |
| A16 | Config → Conta do Claude abre só a tela | `ClaudeActivity.EXTRA_ACCOUNT = "account"`; no `onCreate`: `if (installed && (getIntent().getBooleanExtra(EXTRA_ACCOUNT, false) \|\| !Claude.hasCredential(...))) chooseAccount();`. No editor `openClaude(boolean account)`; `showSettings` chama `openClaude(true)` |
| A15 | Status "Java" sem arquivo | 1.5 |
| B17 | Login: falha ao salvar o token escondida | No catch de `loginWithSubscription`: `append(getString(R.string.claude_login_save_failed, msg) + "\n")` |

### Pacote B

| # | Bug | Correção |
|---|---|---|
| Pull | Histórias sem relação | `Git.pull()` = `git pull --no-rebase --no-edit --allow-unrelated-histories origin "$(git branch --show-current)" \|\| { if [ -n "$(git ls-files -u)" ]; then echo; echo '> Conflito: os dois lados mudaram os mesmos arquivos. Abra os arquivos com <<<<<<<, escolha o que fica, apague as marcas e faça um Commit.'; fi; exit 1; }` |
| B11 | Mensagem do commit apagada antes de rodar | Só apagar se `code == 0` |
| B13 | `commitAll` só confere e-mail | `if [ -z "$(git config user.name)" ] \|\| [ -z "$(git config user.email)" ]; then echo '> Antes do primeiro commit, configure nome e e-mail em ⋮ → Identidade.'; exit 1; fi; git add -A && git commit -m …` |
| B12 | `readIdentity` troca nome/e-mail | `readIdentity()` = `ensureGit() + "echo \"nome=$(git config --global user.name)\"; echo \"email=$(git config --global user.email)\""`; `public static String[] parseIdentity(List<String> lines)` → `{nome, email}` (vazios se faltar, ignora o resto). `editIdentity` usa |
| B23 | `busy` preso | Em `GitActivity.run` e no executor de `editIdentity`: `catch (IOException \| InterruptedException \| RuntimeException e)` |
| B15 | Nome do clone sem limite | `projectNameFromUrl`: cortar em 37 caracteres |
| B20 | Número enorme na memória | `Settings.parseMemoryMb(String)`: não só dígitos → `NumberFormatException`; mais de 6 dígitos → `MAX_MEMORY_MB`; resto limitado como `setMaxMemoryMb`. `Dialogs.editMemory` usa |
| B2/B3 | `VncClient` | Thread de conexão: `catch (IOException \| RuntimeException e)` sempre chamando `onClosed`. Raw e CopyRect: `if (x + w > width \|\| y + h > height \|\| (copy && (sx + w > width \|\| sy + h > height))) throw new IOException("Retângulo fora da tela");`. `skipFully(DataInputStream, long)` (laço com `skipBytes`; se 0, `readByte()`) no lugar de `skipBytes`. `readString`: consumir o que passar de 64 KB |

### Strings (pacote A, em `strings.xml`)

Novas: `project_language` "Linguagem do projeto"; `new_file_title` "Novo arquivo"; `new_file_hint` "main.py, Main.java ou util.Calculadora"; `file_not_text` "Este arquivo é binário ou passa de 1 MB: não dá para abrir no editor."; `search_total` "%1$d no arquivo"; `claude_login_save_failed` "> Não consegui guardar o token: %1$s".

Alteradas: `no_main` → "Nada para executar. Abra um arquivo .py, .c, .cpp, .js, .go, .lua ou .sh, ou uma classe Java com \"public static void main\"."; `memory_help` → "Memória máxima, em MB, de cada programa Java (-Xmx). Entre %1$d e %2$d."

Trocar `@string/new_class` por `@string/new_file_title` em `part_files_panel.xml` e `part_editor_area.xml`; apagar `new_class`, `new_class_hint`, `language_java` se sem uso (grep).

---

## 3. Testes (só JVM)

Pacote A:
- `project/LanguageTest`: `forFileName` (py, `.h`→C, hpp, `MAIN.PY`, `.txt` null); `forRunnableFile("x.h")` null; `installSnippet` do PYTHON contém `apk add --no-progress python3`, a mensagem e `apk update`; SHELL e JAVA `""`; `countErrors` com saída real: gcc 2 erros, undefined reference 1; Python traceback 1, SyntaxError 1; Node ReferenceError 1; Go 2 linhas `./main.go:5:2:` + `panic:` 1; Lua 1; sh 1; javac 2 (movido do `EditorActivityTest`). Nenhum falso positivo em `"Erro: valor inválido\nError: x\n"`. `hasMain`: C `int main(void)`, Go `func main()`, Java só com `// static void main(` = false.
- `project/RunnerTest`: prefere o `.py` aberto; `.txt` aberto + Java com main → Java; sem Java acha `main.py`; `util.c` aberto sem main → `main.c`; `.java` aberto sem main + `main.py` → `main.py`; projeto vazio → null; comando Python contém `cd '/root/projetos/P'`, `exec python3 -u 'main.py'` e `'src/meu arquivo.py'`; C lista `'main.c'` e `'util.c'`, não `outro.c` (que tem main), contém `sem_buffer` e `-lm`; Go contém `GOFLAGS=-buildvcs=false`, `GOTOOLCHAIN=local`, exclui `x_test.go`; Lua `setvbuf("no")`; sh `exec sh`; nenhum comando contém `rm -rf build`; todos `/tmp/pocketdev/P`; `relativePath`.
- `ProjectsTest`: `renameClassInCode` troca construtor e `new Velha()` mas não `VelhaDois` nem `minhaVelha`; rename de `.java` troca construtor no arquivo; `rename("a.py", "meu-script.py")` ok; `"x y.py"` falha; `.java` → `class` falha; `createFile`: `"Foo.java"` → `src/Foo.java` com `public class Foo`, sem pacote; `"main.py"` com modelo; `"dados.txt"` vazio; `"a/b.py"` falha; sem extensão em projeto sem `.java` falha; `createClass("int")` e `("util.class")` falham; `create(dir, "Py", PYTHON)` cria `Py/main.py` sem `src`; `findMainClass` ignora main comentado; `buildRunCommand` (3 testes atualizados): `-cp "$B/classes" 'app.Main'`, `sed 's/.*/"&"/'`, `find src -name '*.java'`, `find . -name '*.java'` (sem src), sem `rm -rf build`; `isEditableText`: byte 0 false, > 1 MB false, texto true.
- `EditorActivityTest`: `navItemDp(1000, 4) == 76`; para h em {320, 360, 411}: `4 * (navItemDp(h, 4) + 8) + 12 <= h - 56` (salvo se preso no mínimo 40); `isKeyboardVisible(2000, 1100)` true, `(2000, 1900)` false; tirar `countCompileErrors`.

Pacote B:
- `project/SyntaxTest`: Python `def` KEYWORD, `# c` COMMENT, `"a#b"` um LITERAL sem comentário; C `#include` KEYWORD; JS crase em duas linhas = LITERAL nas linhas 0 e 1; Lua `--[[ x ]]` COMMENT; sh `echo $#` sem COMMENT; `.java` e `.txt` → null.
- `GitTest`: `pull()` contém `--allow-unrelated-histories`, `--no-edit`, `--no-rebase`; `commitAll` confere `user.name` e `user.email`; `readIdentity` contém `nome=` e `email=`; `parseIdentity(["> Instalando…", "nome=", "email=a@b"])` = `{"", "a@b"}`; `projectNameFromUrl` de nome com 60 caracteres tem 37.
- `SettingsTest` (em `app/src/test/java/com/example/linha/`): `parseMemoryMb("99999999999") == 2048`, `("16") == 32`, `("512") == 512`, `"abc"` lança `NumberFormatException`.

---

## 4. Pacotes (arquivos sem sobreposição)

**Pacote A** (linguagens, editor, Claude, textos e docs): novos `project/Language.java`, `project/Runner.java`, `LanguageTest`, `RunnerTest`. Altera `project/Projects.java`, `ui/EditorActivity.java`, `ui/ProjectsActivity.java`, `ui/ClaudeActivity.java`, `res/values/strings.xml`, `res/layout/part_status_bar.xml`, `part_files_panel.xml`, `part_editor_area.xml`, `ProjectsTest`, `EditorActivityTest` e os docs (seção 5). Usa (sem criar) `Syntax.forFileName` e `new SyntaxLanguage(Syntax)` do pacote B.

**Pacote B** (Git, robustez, destaque de sintaxe): novos `project/Syntax.java`, `ui/SyntaxLanguage.java`, `SyntaxTest`, `SettingsTest`. Altera `project/Git.java`, `ui/GitActivity.java`, `vnc/VncClient.java`, `Settings.java`, `ui/Dialogs.java` (só `editMemory`), `GitTest`.

O app só compila com os dois prontos. Depois: `./gradlew testDebugUnitTest assembleDebug`.

---

## 5. Documentação (pacote A)

- `requirements.md`: RF03 "Criar classes Java (com pacote) e arquivos de qualquer linguagem; renomear e apagar"; RF04 + "Java completo; nas outras linguagens, cores por palavras-chave"; RF09 "(só Java)"; nova RF17 "Executar Python, C, C++, JavaScript (Node.js), Go, Lua e sh, instalando na primeira vez o que faltar" ⚠️; RNF06 número de testes; fora do escopo: "Kotlin (não está nos pacotes do Alpine) e linguagens fora da RF17. Autocompletar só existe para Java."
- `decisions.md`: nova "024 — Outras linguagens pelo Alpine" (tabela linguagem/pacote/comando; instalação na 1ª execução com nova tentativa após `apk update`; escolha do arquivo; saída sem buffer; compilação em `/tmp/pocketdev/<projeto>`; `-Xmx` só Java, sem `ulimit -v`; Go com `GOCACHE`, `GOTMPDIR`, `GOTOOLCHAIN=local`, `-buildvcs=false`; cores por palavras-chave em vez de TextMate; regex de erros). Na 019: "pull com `--allow-unrelated-histories --no-edit`; conflitos se resolvem editando e fazendo Commit". Na 023: "conta os erros do compilador ou interpretador de cada linguagem".
- `setup.md`: tabela de primeiro uso "Python, C/C++, Node.js, Go, Lua | ao executar o primeiro arquivo dessa linguagem | varia; o Go é o maior"; problemas comuns: unrelated histories (corrigido; conflito → editar marcas `<<<<<<<` e Commit), "Go demora na primeira compilação" (cache), "Programa C não mostra a pergunta antes de ler" (já tratado).
- `architecture.md`: fluxo Executar `EditorActivity.run` → `Runner.find`/`Runner.buildCommand` → `LinuxEnvironment.start`; pacote `project` ganha `Language`, `Runner`, `Syntax`; árvore: `projetos/<nome>/` com `src/` só em Java, `/tmp/pocketdev/<nome>` com a saída da compilação.
