# Arquitetura

## Visão geral

```
┌──────────────── App Android (Java, XML) ────────────────┐
│  MainActivity     preparar ambiente (Alpine + JDK)       │
│  ProjectsActivity lista, cria, clona, apaga projetos     │
│  EditorActivity   Sora Editor, abas, explorador, console │
│  GitActivity      tela do Git                            │
│  TerminalActivity TerminalView (Termux) + PTY            │
│  AssistantsActivity instala e abre Claude, Gemini, ...   │
│  DatabaseActivity / DatabaseServer  MariaDB e SQLite     │
│        │ usam                                            │
│  project/  Projects, Git, Assistants, Database (comandos)│
│  vnc/      VncClient, VncView, Touchpad (tela virtual)   │
│        │ falam só com                                    │
│  linux/    LinuxEnvironment ◄── ProotEnvironment         │
└──────────────────────────┬──────────────────────────────┘
                           │ ProcessBuilder
                    ┌──────▼──────┐
                    │   proot     │  (libproot.so do APK)
                    └──────┬──────┘
              ┌────────────▼─────────────┐
              │ Alpine Linux             │
              │ javac · java · git       │
              │ Xvnc · claude · mariadb  │
              │ sqlite3 · bash · sh      │
              └──────────────────────────┘
```

## Pacotes

| Pacote | Responsabilidade |
|---|---|
| `linux` | `LinuxEnvironment` (interface), `ProotEnvironment` (implementação; `ptyCommand` monta a linha de comando do terminal), `LinuxProcess` (processo com entrada e Ctrl+C), `Stoppable` (o que o serviço sabe encerrar), `LinuxService` (serviço em primeiro plano), `TarGzExtractor` |
| `project` | Regras sem Android: `Language` (extensões, modelo, instalação, erros), `Runner` (escolhe o arquivo e monta o comando de cada linguagem), `Syntax` (cores por palavras-chave), `Projects` (criar, renomear, achar o `main`, comando Java), `Git`, `Assistants` (Claude, Gemini, Codex, OpenCode), `Database` (comandos e leitura da saída do MariaDB e do SQLite), `Drivers` (drivers JDBC), `ProjectTree` (árvore do projeto), `OpenTabs` (abas lembradas), `TerminalLinks` (links na tela do terminal) |
| `vnc` | `VncClient` (protocolo RFB 3.8), `VncView` (desenha a tela e repassa toque e teclado), `Touchpad` (regras do mouse em modo touchpad), `ScreenWatch` (decide quando a tela abre sozinha) |
| `ui` | Telas e caixas de diálogo. `BaseActivity` aplica o tema; `Themes` guarda a escolha; `TerminalSessions` mantém as sessões do terminal vivas fora da tela; `DatabaseServer` segura o MariaDB |

O pacote `project` não usa nenhuma classe do Android. Por isso é testado com JUnit puro, sem emulador.

## Como o proot é ligado

`ProotEnvironment.startProcess` monta, para cada comando:

```
libproot.so --kill-on-exit --link2symlink -0 -r <alpine> \
  -b /dev -b /proc -b /sys -b <projetos>:/root/projetos -w /root \
  /usr/bin/env -i HOME=/root PATH=… JAVA_HOME=… TERM=… /bin/sh -c "<comando>"
```

O terminal usa `ProotEnvironment.ptyCommand`: a mesma linha, com `TERM=xterm-256color`, só que o proot é iniciado direto no pseudo-terminal aberto pelo `libtermux.so` (decisão 026). As sessões ficam em `TerminalSessions` e se registram no `LinuxService` por `Stoppable`.
- `LD_LIBRARY_PATH` e `PROOT_LOADER` apontam para a pasta de bibliotecas nativas, onde o Android extrai os `lib*.so` (`useLegacyPackaging = true`).
- `--link2symlink`: o Android não permite hard links (por isso o git usa `core.createObject rename`, decisão 019).
- `-0`: finge ser root, necessário para o `apk`.
- `--kill-on-exit`: os processos do Linux morrem junto com o proot.

## Arquivos no celular

```
/data/data/com.example.linha/
├── files/
│   ├── alpine/                  sistema de arquivos do Linux
│   │   ├── etc/profile.d/compilei.sh     JAVA_HOME, prompt e cores (gravado a cada sessão)
│   │   ├── usr/local/bin/claude          binário do Claude Code
│   │   ├── var/lib/mysql/                dados do MariaDB
│   │   └── root/
│   │       ├── .git-credentials          token do GitHub (permissão 600)
│   │       ├── .compilei/ia.env          chaves de API dos assistentes (permissão 600)
│   │       └── projetos/                 vazio: é o ponto de montagem
│   └── projetos/<nome>/…        projetos do usuário (visíveis ao editor e ao Linux); `src/` só em Java
├── cache/proot-tmp/             arquivos temporários do proot
├── shared_prefs/settings.xml    memória máxima dos programas e tema
├── shared_prefs/tabs.xml        abas abertas de cada projeto
└── shared_prefs/db.xml          histórico das consultas SQL
```

A saída da compilação de cada projeto fica dentro do Linux, em `/tmp/pocketdev/<nome>`, e não na pasta do projeto.

A pasta `files/projetos` é montada em `/root/projetos` dentro do Linux. Assim o editor (Android) e o compilador (Linux) enxergam os mesmos arquivos, sem cópia.

## Fluxos principais

**Executar** (`EditorActivity.run` → `Runner.find` / `Runner.buildCommand` → `LinuxEnvironment.start`)
1. Salva os arquivos alterados.
2. `Runner.find` escolhe o alvo: o arquivo aberto, se der para executar; senão a classe Java com `main`, um nome convencional ou o primeiro arquivo executável.
3. `Runner.buildCommand` monta o comando da linguagem: instala o que falta, compila em `/tmp/pocketdev/<nome>` (fora do projeto) e executa. Em Java é `javac … && java -Xmx…` (via `Projects.buildRunCommand`); se o código usa `javax.swing` ou `java.awt`, antes liga o Xvnc.
4. A saída chega em pedaços e aparece no console; o texto digitado vai para a entrada do processo.

**Serviço em primeiro plano** (`LinuxService`): `ProotEnvironment.run` e `start` registram cada processo antes de ele começar e o retiram quando termina. Com pelo menos um registrado, o serviço fica em primeiro plano com a notificação; com zero, desliga. "Parar tudo" chama `kill` em todos os processos interativos registrados.

**Parar** (`LinuxProcess.kill`): lê `/proc`, junta todos os descendentes do proot e manda SIGKILL, filhos primeiro. Só matar o proot deixava o `java` rodando escondido.

**Tela virtual**
1. O Xvnc sobe com `-localhost -rfbport 5901` e sem senha (só o próprio celular acessa).
2. `VncClient` conecta (tentando de novo até o servidor subir), negocia pixels de 32 bits e recebe retângulos Raw/CopyRect.
3. `VncView` desenha a imagem e converte toques em eventos de mouse e o teclado em teclas X11.

**Git:** a tela monta um comando de shell (`Git.*`) e o roda pelo mesmo `LinuxEnvironment`. Todo texto do usuário passa por `Git.quote` antes de entrar no comando.

**Abrir assistente** (`AssistantsActivity` → `Assistants.openCommand` → `TerminalActivity`): a tela monta o comando de instalar ou abrir, e a `TerminalActivity` o roda numa sessão do `TerminalSessions` (chave `ai:<id>:<projeto>`). A sessão continua viva se a tela fechar. As chaves de API opcionais ficam em `/root/.compilei/ia.env`, lido pelo `profile.d`.

**Consulta SQL** (`DatabaseActivity` → `Database.mariaDbScript` ou `sqliteScript`): o texto vira um script com um separador antes de cada comando, é gravado em `tmp/compilei/consulta.sql` dentro do Linux e passado ao cliente `mariadb` ou `sqlite3`. `Database.parse` lê a saída em tabulação e devolve um resultado por comando. O servidor MariaDB fica em `DatabaseServer`, fora da tela, e também é encerrado pelo "Parar tudo".

## Decisões que moldaram o código

Ver [`decisions.md`](decisions.md). As mais importantes para quem for mexer no código: 004 (interface `LinuxEnvironment`), 015 (proot do Termux), 016 (OpenJDK 17), 019 (git do Alpine), 026 (terminal com PTY), 027 (assistentes de IA no terminal), 030 (banco de dados) e 033 (temas).

## Limites conhecidos do projeto

- Sem gerenciador de janelas na tela virtual: as janelas não têm barra de título nem fechar.
- Sem testes de interface (telas) automatizados; os testes cobrem as regras sem Android (`project`, `vnc` e partes de `linux` e `ui`).
