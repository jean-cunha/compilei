# Registro de decisões

Cada decisão registra o que foi escolhido, por quê, o que foi descartado e o preço da escolha. Uma decisão nunca é apagada: se mudar, ela é marcada como **substituída** e ganha uma nova entrada.

**Status possíveis:** `aceita` · `a validar` · `substituída` · `descartada`

---

## 001 — Java nativo no Android, interface em XML

**Status:** aceita

**Decisão:** o app é Android nativo, escrito em Java, com interface em XML e Material Design.

**Por quê:** Java é a linguagem que estou estudando no curso. O projeto serve de prática direta.

**Preço:** Kotlin é a linguagem preferida pelo Android hoje, então parte dos exemplos e da documentação oficial vai estar em Kotlin.

---

## 002 — Sora Editor como editor de código

**Status:** aceita

**Decisão:** usar o Sora Editor em vez de escrever um editor do zero.

**Por quê:** é uma biblioteca de código aberto, feita para Android e já usada por outras IDEs mobile. Escrever um editor com cores de sintaxe e bom desempenho é um projeto à parte.

---

## 003 — Compilar com o OpenJDK dentro de um Linux embutido

**Status:** aceita (fase 0 passou no emulador e em celular arm64)

**Decisão:** compilar e executar o código com `javac` e `java` do OpenJDK, rodando dentro de um Linux embutido no app.

**Por quê:** o Android não roda bytecode Java comum. Ele usa outro formato (DEX). Com um Linux de verdade, eu tenho o JDK completo sem precisar converter nada.

**Alternativa descartada:** compilador embutido (ECJ ou javac) + D8 para converter em DEX + carregamento das classes pelo Android. Funciona e é o que algumas IDEs fazem, mas exige montar e manter esse fluxo de conversão. Fica como **plano B** se o teste da fase 0 falhar.

---

## 004 — proot embutido, não o Termux externo

**Status:** aceita

**Decisão:** o próprio app liga o ambiente Linux com proot, sem depender do Termux instalado.

**Por quê:**
- O app não depende de outro app instalado e configurado.
- Eu controlo a versão do Linux e dos pacotes.
- Com a IDE aberta na tela, os processos têm mais prioridade do que um Termux em segundo plano.

**Alternativa descartada:** mandar comandos para o Termux instalado. Seria mais rápido de fazer, mas na prática apps que dependem do Termux em segundo plano ficam lentos e o Android costuma fechá-lo.

**Preço:**
- Fica comigo baixar o Linux, montar as pastas e fazer o terminal funcionar.
- A lentidão do proot continua: ela vem do jeito que ele funciona (interceptando chamadas ao sistema), não do Termux.
- O Android 12+ pode matar processos filhos de qualquer app, inclusive deste.

**Cuidado de projeto:** a IDE conversa com o ambiente Linux através de uma interface própria. Assim, trocar o proot por outra solução no futuro não exige reescrever o app.

---

## 005 — Alpine Linux em vez de Ubuntu

**Status:** aceita

**Decisão:** usar o Alpine como distribuição do ambiente embutido.

**Por quê:** é muito menor e mais leve que o Ubuntu (download de poucos MB), inicia mais rápido e já tem o OpenJDK nos repositórios.

**Preço:** o Alpine usa a musl em vez da glibc. Alguns programas feitos para Ubuntu podem não funcionar ou exigir pacotes extras. É um risco a conferir com o Claude Code (decisão 011).

---

## 006 — O Linux é baixado no primeiro uso

**Status:** aceita

**Decisão:** o APK não carrega o Linux. Na primeira vez que abre, o app baixa o Alpine e instala o OpenJDK.

**Por quê:** mantém o APK pequeno e permite atualizar o ambiente sem lançar uma versão nova do app.

**Preço:** o primeiro uso exige internet e alguns minutos de espera.

---

## 007 — Distribuição por APK direto

**Status:** aceita (com uma pendência)

**Decisão:** no início, o app é distribuído por APK direto (GitHub Releases), fora da Play Store.

**Por quê:** a partir do Android 10, apps que miram versões novas do SDK não podem executar binários gravados na própria pasta de dados, e é exatamente isso que o proot precisa fazer. O jeito mais garantido é o do Termux: mirar uma versão antiga do SDK. A Play Store não aceita isso.

**Pendência:** testar o truque de colocar os binários na pasta de bibliotecas nativas do APK, que alguns apps usam para mirar versões novas. Se funcionar, a Play Store volta a ser uma opção.

---

## 008 — Serviço em primeiro plano

**Status:** aceita e implementada na versão 0.6.0 (`LinuxService`)

**Decisão:** o ambiente Linux roda dentro de um serviço em primeiro plano, com notificação fixa enquanto estiver ativo.

**Por quê:** reduz a chance de o Android encerrar o ambiente enquanto um programa compila ou roda.

**Como ficou:**
- O serviço fica ativo enquanto houver qualquer processo do Linux (programa, terminal, Git, Claude, instalação) e some sozinho quando o último termina. Os processos se registram no `ProotEnvironment`; as telas não sabem do serviço.
- A notificação mostra quantos processos estão rodando e tem o botão "Parar tudo".
- No emulador, com o app em segundo plano, o processo ficou com `oom_score_adj` 200 (nível de serviço em primeiro plano) e o programa seguiu rodando após 60 segundos fora do app.
- Como o app mira o SDK 28, ele não pode pedir a permissão de notificação diretamente, e o pedido automático do Android não apareceu no Android 17. Por isso o app mostra um aviso uma vez, com um botão para as configurações de notificação. Sem a permissão, o serviço continua protegendo os processos; só a notificação fica escondida.
- Fechar a tela do editor (botão Voltar) ainda encerra o programa daquela tela, de propósito.

**Medidas extras:**
- Manter poucos processos abertos ao mesmo tempo.
- Documentar no `setup.md` a opção de desenvolvedor que desliga a restrição de processos filhos (nas versões mais novas do Android) e o comando adb equivalente (nas mais antigas).

---

## 009 — Limite de memória pela JVM, não por máquina virtual

**Status:** aceita

**Decisão:** o usuário configura a memória máxima de cada programa executado. A IDE passa esse valor para a JVM com `-Xmx`.

**Por quê:** entrega o controle de RAM que eu queria sem precisar de um sistema operacional inteiro.

---

## 010 — Máquina virtual completa

**Status:** descartada

**Ideia:** criar dentro do app um sistema Linux completo em máquina virtual, com RAM configurável.

**Por que foi descartada:**
- **VM com aceleração de hardware (AVF):** a API é restrita e não está disponível para apps de terceiros. Ela só funciona em alguns aparelhos, e só com liberação via adb para desenvolvimento.
- **VM emulada (QEMU):** roda em qualquer celular, mas simula o processador inteiro por software. Fica lenta demais para Java e Node.
- Nos dois casos, fazer a VM seria um projeto maior que a IDE inteira.

---

## 011 — Claude Code dentro do Alpine

**Status:** aceita (o Claude Code roda no Alpine via proot; ver decisões 026 e 027)

**Decisão:** instalar e executar o Claude Code dentro do Alpine, no terminal da IDE, apontando para a mesma pasta de projetos do editor.

**O que falta validar:**
- Se o Claude Code roda no Alpine via proot (risco da musl, decisão 005).
- O desempenho no celular.
- Se o editor detecta e recarrega os arquivos alterados pelo Claude.

---

## 012 — Riscos primeiro

**Status:** aceita

**Decisão:** a fase 0 do roteiro é um teste técnico (baixar o Alpine, ligar o proot, compilar e rodar um `Hello World`) antes de qualquer interface.

**Por quê:** é a parte que pode inviabilizar o projeto. Descobrir isso na primeira semana custa pouco; descobrir no terceiro mês, depois do editor pronto, custa caro.

---

## 013 — APK gerado pelo GitHub Actions

**Status:** aceita

**Decisão:** o APK é compilado na nuvem pelo GitHub Actions e baixado de lá.

**Por quê:** o computador do curso pode não ter o Android SDK configurado.

---

## 014 — Nome do projeto

**Status:** a validar

**Decisão:** "PocketDev" era o nome provisório e será trocado.

**Por quê:** "Pocket + Dev" (PocketDev) é genérico e não diferencia o projeto. Antes de definir o nome final, conferir se ele está livre no GitHub e na Play Store.

**Atualização (0.9.0):** o nome passou a ser **Compilei** (decisão 032). Falta conferir se está livre no GitHub e na Play Store.

---

## 015 — proot do Termux, não o do Alpine

**Status:** aceita (validada no emulador x86_64 e em celular arm64)

**Decisão:** o APK leva o proot compilado pelo projeto Termux (`libproot.so`, `libproot-loader.so`, `libtalloc2.so`, `libandroid-shmem.so`), empacotados como bibliotecas nativas com `useLegacyPackaging = true`.

**Por quê:** o `proot-static` do Alpine usa a chamada `fork` antiga, que o Android bloqueia em x86_64 (o processo morre com SIGSYS). O build do Termux é feito para Android e funciona.

**Preço:** o binário precisa de dois ajustes no app: o nome `libtalloc.so.2` foi trocado por `libtalloc2.so` dentro do `proot` (o Android só empacota `lib*.so`) e é preciso definir `LD_LIBRARY_PATH` e `PROOT_LOADER`. O proot é GPL: guardar a licença e o código-fonte ao distribuir.


---

## 016 — OpenJDK 17 em vez do 21

**Status:** aceita

**Decisão:** instalar o `openjdk17-jdk` do Alpine, com `-XX:+UseSerialGC`.

**Por quê:** no proot, o OpenJDK 21 falhou cerca de 1 vez em 4 na inicialização ("Failed to mark memory page as executable"). O 17 passou em 60 de 60 execuções. O erro não vem de permissão (SELinux), e a causa exata não foi achada.

**Preço:** Java 17 em vez de 21. Reavaliar o 21 ou o 25 no celular real.

---

## 017 — targetSdk 28

**Status:** aceita

**Decisão:** `targetSdk = 28` (aplica a decisão 007). Confirmado no emulador: o app roda no domínio `untrusted_app_27` e o proot consegue executar binários da pasta de dados.

---

## 018 — Tela virtual para Swing/AWT (Xvnc + cliente VNC próprio)

**Status:** aceita (testada no emulador)

**Decisão:** quando o projeto usa `javax.swing` ou `java.awt`, o app liga um Xvnc (pacote `tigervnc` do Alpine) dentro do Linux e mostra a tela dele numa área do editor. O app conversa com o Xvnc por um cliente VNC escrito no próprio app (protocolo RFB 3.8, só Raw e CopyRect), pela porta local 5901.

**Por quê:**
- O Linux embutido não tem tela; sem isso, Swing dá `HeadlessException`.
- O Xvnc é servidor gráfico e servidor VNC num processo só.
- O cliente próprio tem cerca de 300 linhas e evita depender de uma biblioteca VNC. Na conexão local, pixels sem compressão são rápidos o bastante.

**Detalhes:**
- A tela virtual tem metade dos pixels da área disponível, para as janelas aparecerem legíveis (cada pixel vira 2x2).
- A extensão MIT-SHM fica desligada: o Android não tem memória compartilhada System V.
- O Xvnc é instalado na primeira execução de um programa com janela (download de cerca de 40 MB) e morre junto com o programa (`--kill-on-exit` + o Parar mata a árvore de processos).

**Preço:** não há gerenciador de janelas: as janelas não têm barra de título nem botão de fechar, e não dá para arrastá-las. Para encerrar, use o Parar.

**Alternativas descartadas:** Xvfb + x11vnc (dois processos); só mostrar imagens da janela (sem interação).

---

**Atualização (0.7.0):** a tela virtual tem no mínimo 1024x768, com a proporção da área disponível e no máximo 2048 de cada lado, porque janelas maiores que a tela ficavam cortadas. Ela aparece inteira. Dois dedos dão zoom e movem a imagem, e o botão de tela inteira volta ao normal. Para separar toque de gesto, o botão do mouse só é apertado quando o dedo se move, demora 150 ms ou sai da tela.

**Atualização (0.9.0):** o mouse da tela virtual passou a ser um touchpad, com cursor próprio (decisão 029).

## 019 — Git do Alpine em vez do JGit

**Status:** aceita (substitui o JGit previsto no README)

**Decisão:** as operações de Git usam o `git` de verdade, instalado no Alpine na primeira vez em que são usadas. A tela Git do app só monta e roda os comandos.

**Por quê:**
- É o mesmo Git do computador: mesmas mensagens e mesmo comportamento, e nada de recursos que faltam.
- O JGit tem problemas conhecidos no Android (partes da API de arquivos do Java) e aumentaria o APK.
- Combina com a arquitetura: compilar, executar e agora versionar acontecem todos dentro do Linux.

**Configurações automáticas:**
- `safe.directory '*'`: os arquivos pertencem ao usuário do app, não ao root falso do proot.
- `core.createObject rename`: **obrigatório.** O Android proíbe hard links e o proot os troca por links simbólicos (`--link2symlink`). O git cria objetos por link e depois apaga a pasta temporária, o que deixava commits e pushes corrompidos ("missing blob", "nonexistent object").
- `credential.helper store`: o token do GitHub fica em `/root/.git-credentials`, dentro da pasta privada do app.

**Preço:** download extra de alguns MB na primeira vez; as mensagens do git ficam em inglês.

**Clone:** `git clone --no-local`, porque caminhos locais usariam hard links, que falham no proot ("hardlink different from source"); não muda nada para URLs https.

**Pull:** `git pull --no-rebase --no-edit --allow-unrelated-histories`; conflitos se resolvem editando os arquivos e fazendo Commit.

**Validado no emulador:** init, commit, histórico, remoto, push e pull para um repositório local (`git fsck` ok), clone de um repositório público do GitHub. **Não testado:** push para o GitHub com token.

---

## 020 — Terminal por pipes (sem pseudo-terminal)

**Status:** substituída pela decisão 026

**Decisão:** o terminal roda `sh -i` ligado ao app por pipes, com prompt `PS1` mostrando a pasta atual. A tela tem campo de comando, histórico (↑ ↓), Ctrl+C (SIGINT nos programas do shell, sem encerrar o shell), Ctrl+D e Limpar.

**Por quê:** um pseudo-terminal exigiria o `script` do util-linux (pacote extra) ou código nativo para `openpty`; o Android/Java não oferece isso direto. Para comandos comuns (ls, cat, git, javac, java, apk) os pipes bastam.

**Preço:** programas de tela cheia (vim, nano, top, less) e o completar com Tab não funcionam, e não há cores. Reavaliar com um PTY de verdade se isso fizer falta (candidato: `script -qec` do `util-linux-misc`).

**Validado no emulador:** comando simples, `sleep 100` interrompido pelo Ctrl+C com o shell continuando vivo.

---

## 021 — Claude Code em modo de comando único (`claude -p`)

**Status:** substituída pela decisão 027 (a instalação e a versão fixa continuam valendo)

**Decisão:** o app baixa o binário nativo do Claude Code para musl (pacote `@anthropic-ai/claude-code-linux-<arch>-musl` do npm, versão fixa 2.1.333, cerca de 180 MB de download e 400 MB em disco) e o instala em `/usr/local/bin/claude` no Alpine, junto com `libgcc`, `libstdc++` e `ripgrep`. A tela "Claude Code" roda `claude -p "<pergunta>" --permission-mode acceptEdits` na pasta do projeto; perguntas seguintes usam `--continue`.

**Validado (emulador x86_64):**
- O binário musl roda no Alpine via proot (`claude --version`).
- Instalação feita pelo próprio app.
- A pergunta chega à API da Anthropic (com chave falsa, volta "Invalid API key").

**Não validado:** resposta real com chave válida, edição real de arquivos, celular arm64, consumo de memória e de bateria no celular.

**Credencial:** chave de API ou token de assinatura (`claude setup-token`, gerado num computador). Fica em `/root/.pocketdev-claude-env` dentro da pasta privada do app, com permissão só para o dono. O login interativo por navegador não funciona sem terminal.

**Limites do modo -p:**
- A resposta aparece inteira no fim (sem streaming).
- Só edições de arquivo são liberadas (`acceptEdits`); comandos de shell pedidos pelo Claude ficam bloqueados.
- Não há a interface interativa do `claude`, que exige um terminal de verdade (ver decisão 020).

**Integração com o editor:** ao voltar para o editor, os arquivos abertos sem alterações pendentes são relidos do disco e o explorador é atualizado.

## 022 — Login com a assinatura dentro do app (`claude setup-token` num pseudo-terminal)

**Status:** substituída pela decisão 027

**Contexto:** sem chave de API, a única saída era gerar um token de assinatura num computador e colar no app.

**Decisão:** o app roda `claude setup-token` dentro de `script` (pacote `util-linux-misc`), que cria um pseudo-terminal dentro do Linux, sem código nativo. O app:

1. acha o link de login na saída e abre no navegador;
2. pede o código que aparece depois do login (precisa ter o `#` do meio);
3. digita o código e, separado, o Enter (juntos, a tela do Claude trataria tudo como texto colado);
4. acha o token `sk-ant-oat…` na saída e guarda como `CLAUDE_CODE_OAUTH_TOKEN`, como na decisão 021.

Se o código for recusado, a mensagem do Claude (linha com ✘) aparece na conversa e o app pede o código de novo. Colunas largas (500) evitam que o link e o token sejam quebrados.

**Testado no emulador** até a recusa de um código falso pelo servidor; falta um login de verdade.

## 023 — Visual novo (tema escuro roxo)

**Decisão:** o editor segue o design escolhido pelo autor: barra com logo e nome do projeto (toque troca de projeto), abas com ícone e X, botão roxo de executar (vira parar, vermelho), barra de status (problemas, linha e coluna, linguagem), painel de arquivos com pastas recolhíveis e navegação Arquivos / Buscar / Git / Config.

- **Em pé:** painéis e navegação embaixo. Com o teclado aberto, eles saem e aparece a barra de símbolos.
- **Tela larga (600 dp ou mais):** navegação e explorador na lateral.

A troca é feita movendo as views no `EditorActivity`, sem recriar a tela, para não parar o programa em execução ao girar o celular.

A barra de status conta os erros do compilador ou interpretador de cada linguagem (decisão 024) e mostra "N erros".

---

## 024 — Outras linguagens pelo Alpine

**Status:** aceita

**Decisão:** além de Java, o app executa Python, C, C++, JavaScript, Go, Lua e sh com os pacotes do Alpine. O `Runner` escolhe o arquivo e monta o comando; a `Language` guarda extensões, modelo, instalação e regex de erros.

| Linguagem | Pacote do Alpine | Comando |
|---|---|---|
| Python | `python3` | `python3 -u arquivo.py` |
| C | `gcc musl-dev` | `gcc -o programa arquivos… -lm` |
| C++ | `g++ musl-dev` | `g++ -o programa arquivos…` |
| JavaScript | `nodejs` | `node arquivo.js` |
| Go | `go` | `go build -o programa arquivos…` |
| Lua | `lua5.4` | `lua5.4 arquivo.lua` |
| sh | (já vem) | `sh arquivo.sh` |

- **Instalação na primeira execução:** se o comando não existe, roda `apk add`; se falhar, tenta de novo depois de `apk update`. O log vai para `/tmp/apk-*.log` e só aparece se as duas tentativas falharem.
- **Binário que não roda depois de instalar:** o check executa o programa (`gcc --version`, `g++ --version`); se falhar mesmo após o `apk add` (hard links no proot), roda `apk fix` e confere de novo. No Node, o modelo chama `process.stdin.destroy()` depois de `rl.close()`: no app a entrada fica aberta e sem isso o Node nunca termina.
- **Qual arquivo executar:** o arquivo aberto, se der para executar (em C, C++ e Go, só se tiver `main`; senão o primeiro com `main`). Sem arquivo executável aberto: classe Java com `main`, depois nomes convencionais (`main.py`, `main.c`, `main.cpp`, `index.js`, `main.js`, `main.go`, `main.lua`, `main.sh`) e, por fim, o primeiro arquivo executável.
- **Saída sem buffer:** Python com `-u`, Lua com `setvbuf("no")` e, em C e C++, uma biblioteca mínima com `constructor` que desliga o buffer do `stdout`. Assim a pergunta aparece antes de o programa ler a resposta.
- **Compilação fora do projeto:** a saída fica em `/tmp/pocketdev/<projeto>`, nunca dentro da pasta do projeto. Nada de `rm -rf build` na raiz.
- **Memória:** `-Xmx` só vale para Java. Não há `ulimit -v`, que quebra o Go e o Node.
- **Go:** `GOCACHE=/root/.cache/go-build` (a primeira compilação demora, as outras usam o cache), `GOTMPDIR` na pasta de saída, `GOTOOLCHAIN=local` (não baixa outra versão) e `GOFLAGS=-buildvcs=false` (o projeto pode não ser um repositório).
- **Cores por palavras-chave:** um analisador próprio (`Syntax`) em vez de gramáticas TextMate, que pesariam no APK e exigiriam mais bibliotecas. Só Java tem autocompletar.
- **Erros na barra de status:** regex por linguagem (`Language.countErrors`): `arquivo.java:N: error:` no Java, `arq:L:C: error:` e `undefined reference` no C/C++, traceback com `File "…", line N` no Python, `Error … at` no Node, `arq.go:L:C:` e `panic:` no Go, `lua5.4: arq:N:` no Lua e `line N:` no sh.

**Preço:** a primeira execução de cada linguagem baixa pacotes (o Go é o maior). Kotlin ficou de fora porque não existe nos pacotes do Alpine.

**Validado no emulador (0.8.0), pelo botão Executar:** projeto novo de cada linguagem com o modelo, entrada pelo teclado e resposta: Python (instalado na hora), C, C++, JavaScript, Go, Lua e sh. Erro de compilação em C contado na barra de status ("2 erros"). Laço infinito com saída sem parar: a tela continua respondendo e o Parar funciona. **Não validado:** celular arm64.

## 025 — Saída em lotes e configChanges

**Decisão:** a saída dos processos (programa, terminal, Claude, Git) é juntada num buffer e entregue à tela no máximo a cada 50 ms (`OutputBatcher`), com um único `setText` por entrega. A saída pendente é entregue antes de tratar o fim do processo.

**Por quê:** um programa que imprime sem parar (`python -u`, C sem buffer) gerava um `runOnUiThread` com `setText` de até 200 mil caracteres por pedaço de 4096 e travava a tela (ANR).

- **Execução antiga:** cada execução do editor tem um número (`runToken`); saída e fim de uma execução antiga são ignorados. Parar só mata o processo se ele existir; o cancelamento da espera da tela vale só sem processo.
- **configChanges:** as telas do editor, terminal, Claude, Git e a principal tratam `orientation|screenSize|screenLayout|smallestScreenSize|keyboard|keyboardHidden|navigation|uiMode|density|fontScale`, para nenhuma mudança de configuração recriar a tela e matar o programa. No modo clone do Git, o clone só começa se a tela não foi restaurada.

---

## 026 — Terminal de verdade com a biblioteca do Termux

**Status:** aceita (falta conferir no emulador, ver "Riscos" do plano 0.9.0)

**Decisão:** o terminal usa `terminal-view` e `terminal-emulator` do Termux (versão v0.118.1, pelo JitPack, licença Apache-2.0). O `libtermux.so` da biblioteca abre o PTY nativo. O app inicia o proot direto nesse PTY, com `TERM=xterm-256color`, e dentro dele roda `bash -l` (ou `ash -l`). O arquivo `/etc/profile.d/compilei.sh` ajusta `JAVA_HOME`, o prompt e o `ls` colorido.

As sessões ficam vivas fora da tela (`TerminalSessions`) e se registram no `LinuxService` por meio da interface `Stoppable`. Assim o "Parar tudo" também mata o terminal e os assistentes de IA. Girar a tela ou sair do terminal não encerra a sessão; para fechar, use ⋮ → Encerrar sessão ou `exit`.

**Por quê:** a decisão 020 não tinha cores, `vim`, `nano`, `top`, Tab nem Ctrl+C de verdade. Escrever um emulador de terminal do zero seria muito mais trabalho do que usar o do Termux.

**Preço:** o app depende do JitPack para compilar. As cores do emulador são globais (`TerminalColors.COLOR_SCHEME`), então no tema Claro alguns programas podem escrever texto claro sobre fundo claro.

---

## 027 — Assistentes de IA dentro do terminal

**Status:** aceita (falta testar o login com contas reais)

**Decisão:** o Claude Code, o Gemini CLI, o Codex e o OpenCode rodam na interface original de cada um, dentro do terminal da decisão 026. A tela "Assistentes de IA" instala, abre e remove cada um. As versões são fixas: Claude Code 2.1.333, Gemini CLI 0.71.1, Codex 0.172.0 e OpenCode 1.19.6. Os três últimos vêm do npm (Node.js do Alpine).

**Por quê:** o modo `-p` da decisão 021 bloqueava comandos de shell e não mostrava a resposta aos poucos. Com o terminal de verdade, cada ferramenta funciona como no computador, inclusive o login pela própria ferramenta (`/login` no Claude, link no navegador no Gemini, `codex login --device-auth`).

**Chaves de API:** opcionais, em `/root/.compilei/ia.env` (permissão 600), lidas pelo `profile.d`. O login por `setup-token` com `script` da decisão 022 saiu.

**Preço:** o login depende de copiar e colar no terminal (o menu tem "Abrir link"). O OpenCode não foi testado no app.

---

## 028 — Árvore a partir da raiz e abas lembradas

**Status:** aceita

**Decisão:** o explorador mostra o projeto inteiro desde a raiz (esconde `.git`, `node_modules` e o `build` da raiz), com pastas antes de arquivos. Tocar numa pasta a recolhe e a seleciona; "novo arquivo" e "nova pasta" criam na pasta escolhida (ou na do arquivo aberto, ou em `src`). As abas abertas de cada projeto ficam em `shared_prefs/tabs.xml` e voltam ao reabrir o projeto.

**Por quê:** a árvore antiga só mostrava `src` e escondia o `README.md` e as pastas de dados. Perder as abas a cada vez era incômodo.

---

## 029 — Mouse em modo touchpad

**Status:** aceita

**Decisão:** na tela virtual, um dedo move um cursor próprio de forma relativa (com ganho pela velocidade). Toque rápido é clique, dois toques são duplo clique, toque seguido de arrasto é arrastar, dois dedos descendo e subindo é clique direito, e dois dedos movendo é rolagem (roda do mouse). Pinça dá zoom, e o zoom acompanha o cursor. O modo antigo (toque direto) continua disponível por um botão. O atalho "Tela" na barra de status avisa quando a tela do programa muda.

**Por quê:** o toque direto era impreciso em janelas pequenas e não tinha clique direito nem rolagem.

---

## 030 — Banco de dados local

**Status:** aceita (falta conferir no emulador)

**Decisão:** o app oferece o MariaDB do Alpine (compatível com MySQL) e o SQLite. O servidor liga em `127.0.0.1:3306`, com o usuário `app` e a senha `app`, só para o próprio celular, e o banco `teste` já criado. As consultas rodam pelo cliente do Linux (`mariadb` ou `sqlite3`) com saída em tabulação e separadores próprios (`Database.parse`), e o resultado aparece em grade. Os drivers JDBC (MariaDB e sqlite-jdbc) são baixados do Maven Central para `lib/` do projeto, que o Executar já coloca no classpath.

**Por quê:** o MariaDB está no Alpine e é o mais usado em cursos. Chamar o cliente evita levar um driver JDBC dentro do app.

**Banco na nuvem:** fica com o programa do usuário. Os programas do Linux têm internet e conectam direto; o app não guarda nada na nuvem.

**Limites:** no SQLite o modo tabulação não escapa tab nem quebra de linha dentro dos valores. O texto "NULL" e o valor nulo aparecem iguais. Cada resultado mostra até 500 linhas.

---

## 031 — Projetos Web

**Status:** aceita (falta conferir `busybox-extras httpd` no emulador)

**Decisão:** projetos HTML/CSS/JS abrem uma pré-visualização numa WebView dentro do editor. O servidor é o `busybox-extras httpd` na porta 8080, só em `127.0.0.1`. Como o `targetSdk` é 28, o tráfego sem TLS vem bloqueado: um `network_security_config` libera só `127.0.0.1` e `localhost`.

**Por quê:** é leve (menos de 1 MB) e não precisa de Node nem de Python.

---

## 032 — Nome Compilei e logo

**Status:** aceita (com uma pendência)

**Decisão:** o app se chama **Compilei**. O logo é um check verde seguido de um cursor de terminal, em fundo azul-petróleo (#17222E), e a marca é escrita em Space Grotesk (licença OFL), com o "i" final em verde. O ícone adaptável tem versão monocromática.

**Pendência:** o `applicationId` e o pacote `com.example.linha` ficam como estão, porque mudar apagaria os dados de quem já instalou. **Decidir e trocar antes de publicar na Play Store.**

---

## 033 — Temas por atributos

**Status:** aceita

**Decisão:** três temas: Roxo (padrão), Verde (escuro, cores do logo) e Claro. As cores vêm de atributos (`pdBg`, `pdSurface`, `pdAccent` e outros), definidos em cada tema. Os layouts usam `?attr/pdX` e o Java usa `Themes.color(ctx, R.attr.pdX)`. Toda tela estende `BaseActivity`, que aplica o tema e recria a tela quando ele muda. No editor, a troca só acontece sem programa rodando. O esquema de cores do editor (`PocketScheme.create`) e do terminal (`Themes.terminalColors`) seguem o tema.

**Por quê:** o dono quis manter o roxo como padrão e ter também um tema verde da marca e um claro. Trocar o padrão para o verde é uma linha em `Themes.normalize`.

---

## 034 — Publicação no GitHub

**Status:** aceita (o workflow foi escrito, mas ainda não rodou no GitHub)

**Decisão:** o repositório tem `README.md`, `THIRD_PARTY_NOTICES.md` e `.github/workflows/build.yml`, que roda `testDebugUnitTest assembleDebug` e guarda o APK de depuração como artefato. O `.gitignore` deixa de fora APKs, chaves e a pasta `.idea`.

**Licença: GPL-3.0-or-later** (escolha do autor). Arquivo `LICENSE` com o texto oficial da FSF e aviso no `README.md`. É coerente com os binários GPL-2.0 do proot que o APK leva (como programas separados) e com o Termux. Ao publicar, manter `THIRD_PARTY_NOTICES.md` e os links para o código-fonte do proot e do talloc.

---

## 035 — Janelas automáticas em outras linguagens

**Status:** aceita

**Decisão:** `Gui.detect` olha o código do alvo e escolhe o kit: tkinter/turtle e pygame (Python), GTK3, SDL2 e GLUT (C/C++), LÖVE (Lua) e Swing/AWT (Java). Com kit, o "Executar" liga a tela virtual para qualquer linguagem, instala os pacotes do kit na primeira vez e, em C/C++, compila com as flags do `pkg-config`. OpenGL e SDL rodam por software (`LIBGL_ALWAYS_SOFTWARE=1`) e sem som (`SDL_AUDIODRIVER=dummy`, `ALSOFT_DRIVERS=null`), porque o proot não alcança a GPU nem o áudio do Android. O "Novo projeto" ganhou modelos com janela.

**Por quê:** o usuário quer interfaces gráficas além do Java sem configurar nada.

---

## 036 — `sudo` e `apt` de mentirinha

**Status:** aceita

**Decisão:** `Shims.ensure` grava `/usr/local/bin/sudo`, `apt` e `apt-get`. O `sudo` ignora as opções e roda o comando (já somos root). O `apt` traduz para `apk` e troca nomes do Ubuntu pelos do Alpine (tabela em `Shims.table`). Pacote que não existe: mensagem sugerindo `apk search`; como no apt, nada é instalado. `PIP_BREAK_SYSTEM_PACKAGES=1` deixa `pip install` funcionar.

**Por quê:** os tutoriais da internet são para Ubuntu.

---

## 037 — Primeira abertura, Configurações e visual próprio

**Status:** aceita

**Decisão:** a primeira tela pede o tema (cartões com miniatura do editor, `ThemePicker`) antes de preparar o Linux. `SettingsActivity` reúne tema, tamanho da letra, memória, touchpad e versão; abre pela engrenagem dos projetos e pelo "Config." do editor. A tela de projetos tem cabeçalho próprio, atalhos (Terminal, Banco de dados, Assistentes IA, Clonar Git) e cartões com selo da linguagem, arquivos, última mudança e ramo (`ProjectInfo`).

**Por quê:** o usuário achou o visual genérico e quis escolher o tema logo no começo.

---

## 038 — ID do pacote definitivo

**Status:** aceita

**Decisão:** `applicationId` passa a ser `io.github.jean_cunha.compilei`. O `namespace` (pacote do código Java) continua `com.example.linha` para não mexer em todos os arquivos.

**Por quê:** `com.example` é recusado em lojas e não identifica o autor. Consequência: no Android é outro app; quem tinha a 0.9 instalada precisa instalar a 0.10 do zero (os projetos da versão antiga não passam sozinhos; copie pelo Git antes).

---

## 039 — Importar do celular

**Status:** aceita

**Decisão:** "Novo projeto" oferece "Criar projeto novo", "Importar pasta do celular" e "Importar arquivo .zip", pelo seletor do Android (Storage Access Framework, sem permissão de armazenamento). O zip é conferido inteiro antes de extrair (recusa `..` e caminhos absolutos); se tudo está numa pasta raiz única (zip do GitHub), ela é tirada, e o nome perde `-main`/`-master`. No editor, "+" → "Importar do celular" copia arquivos para a pasta escolhida; `.jar` vai para `lib/`. Lógica pura em `Importer`, tela em `PhoneImport`/`ImportProgress`.

**Por quê:** o usuário baixa projetos (Maven, GitHub) no celular e quer abri-los no app.

---

## 040 — Projetos Maven

**Status:** aceita

**Decisão:** com `pom.xml` na raiz, o Executar instala `maven` na primeira vez, roda `mvn compile dependency:build-classpath` (dependências em `/root/.m2`) e executa a classe main com `target/classes` + o classpath gerado + `lib/*.jar`. `MAVEN_OPTS` leve para o celular. `target/` some da árvore. Gradle ainda não: o app avisa e compila só `src/main/java`. Modelo "Java com Maven" no Novo projeto.

**Por quê:** projetos Java da internet quase sempre são Maven.

---

## 041 — Tela do Git guiada

**Status:** aceita

**Decisão:** a tela do Git mostra um cartão de situação (ramo, para onde envia, "N arquivos alterados", "N versões para enviar/baixar"), passos para começar (iniciar, nome e e-mail, conectar ao GitHub com explicação do token), alterações com selo e diff ao tocar, "Salvar versão (commit)", "Enviar (push)"/"Baixar (pull)" e histórico. Erros comuns do git viram frases com o que fazer; a saída bruta fica em "Detalhes técnicos". Parsers puros: `GitStatus`, `GitHistory`, `GitDiff`, `GitErrors`, `GitSnapshot`.

**Por quê:** o usuário achou o Git "confuso e pouco claro"; ele mostrava botões crus e a saída do git.

---

## 042 — Assinatura fixa e atualização por cima

**Status:** aceita

**Decisão:** o Gradle assina debug e release com `~/.android/compilei.keystore` (cópia da chave que assinou a 0.10 e a 0.11; SHA-256 do certificado `e84e03df…a41c`), ou com o arquivo de `COMPILEI_KEYSTORE`. A chave fica fora do repositório (`*.keystore` no `.gitignore`). Cada versão sobe o `versionCode`. Mesmo `applicationId` + mesma chave + `versionCode` maior = o Android oferece "Atualizar" e mantém os projetos.

**Por quê:** o usuário quer instalar o APK novo por cima, sem perder nada. Se a chave se perder, o celular recusa a atualização e é preciso desinstalar (perdendo os projetos): guarde uma cópia do `compilei.keystore`. APKs gerados pelo GitHub Actions usam outra chave e não atualizam por cima.

---

## 043 — Maven completo e Spring Boot

**Status:** aceita

**Decisão:** o módulo Maven é o pom.xml mais próximo subindo do arquivo da main (ou até 3 níveis abaixo da raiz); com pai multi-módulo, roda `mvn -pl <módulo> -am` a partir do pai. A main preferida é a do arquivo aberto; senão a classe `@SpringBootApplication`; nunca `src/test`. `Maven.requiredJava` lê o pom e escolhe openjdk17, 21 ou 25 (instalados na primeira vez, com `JAVA_HOME`). Classpath só de runtime. Spring Boot roda com pelo menos 512 MB. A saída do mvn é filtrada (erros, avisos, "baixado: x.jar"). Quando o log diz "Tomcat/Netty/Jetty/Undertow started on port N", o editor abre a prévia em `http://127.0.0.1:N/`. Sem pom, Java continua no javac.

**Por quê:** projetos Spring Boot caíam no javac e não achavam as dependências.

**Atenção:** no Android, `java.util.regex` usa ICU, que exige `\}` escapado; o JVM do PC aceita `}` solto. Um padrão assim passou nos testes e quebrou no app — testar no emulador sempre.
