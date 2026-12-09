# Requisitos

Estado de cada requisito na versão 0.12.0.

**Legenda:** ✅ feito e testado no emulador · 📱 testado também em celular real · ⚠️ feito, não testado a fundo · ❌ não feito

## Requisitos funcionais

| # | Requisito | Estado |
|---|---|---|
| RF01 | Baixar e instalar o Linux (Alpine) e o JDK no primeiro uso | 📱 |
| RF02 | Criar, listar, abrir e apagar projetos | ✅ |
| RF03 | Criar classes Java (com pacote) e arquivos de qualquer linguagem; renomear e apagar | ✅ |
| RF04 | Editar com cores de sintaxe, números de linha, autocompletar e várias abas. Java completo; nas outras linguagens, cores por palavras-chave | ✅ |
| RF05 | Salvar automaticamente ao sair do editor, ao executar e ao abrir Git, terminal ou Claude | ✅ |
| RF06 | Compilar (`javac`) e executar (`java`) o projeto inteiro | 📱 |
| RF07 | Console com saída em tempo real e entrada pelo teclado | ✅ |
| RF08 | Parar o programa, inclusive em loop infinito, sem deixar processos | ✅ |
| RF09 | Limite de memória por programa (`-Xmx`), configurável (só Java) | ✅ |
| RF10 | Programas com janela (Swing/AWT) numa tela virtual com toque e teclado | ✅ |
| RF11 | Git: iniciar, commit, status, histórico, remoto, push, pull, clonar | ✅ (push ao GitHub com token: ⚠️ não testado) |
| RF12 | Terminal com pseudo-terminal real: cores, vim/nano/top, teclas extras, copiar e colar, zoom | ⚠️ (falta conferir no emulador) |
| RF13 | Assistentes de IA (Claude Code, Gemini CLI, Codex, OpenCode) no terminal, com login pela própria ferramenta | ⚠️ falta testar com contas reais (decisão 027) |
| RF14 | Erros do compilador clicáveis, levando à linha | ❌ |
| RF15 | Programa continua rodando com o app em segundo plano, com notificação e "Parar tudo" | ✅ (decisão 008) |
| RF16 | APK gerado automaticamente pelo GitHub Actions | ⚠️ workflow escrito, não rodado (decisões 013 e 034) |
| RF17 | Executar Python, C, C++, JavaScript (Node.js), Go, Lua e sh, instalando na primeira vez o que faltar (decisão 024) | ✅ (testado no emulador; falta o celular arm64) |
| RF18 | Árvore do projeto inteiro; criar arquivo e pasta na pasta escolhida; abas lembradas (decisão 028) | ⚠️ |
| RF19 | Tela virtual com touchpad (cursor próprio, cliques, arrastar, rolagem) (decisão 029) | ⚠️ |
| RF20 | Atalho sempre visível para a Tela e a Página | ⚠️ |
| RF21 | Servidor MariaDB local, SQLite, editor de SQL com resultados em grade e histórico; drivers JDBC em lib/ (decisão 030) | ⚠️ |
| RF22 | Projetos Web com servidor local e pré-visualização (decisão 031) | ⚠️ |
| RF23 | Temas Roxo, Verde e Claro (decisão 033) | ⚠️ |

## Requisitos não funcionais

| # | Requisito | Situação |
|---|---|---|
| RNF01 | Funcionar sem internet depois da instalação inicial | Sim, exceto Git remoto, assistentes de IA, banco na nuvem, download de drivers e `apk add` |
| RNF02 | Arquiteturas arm64 e x86_64 | O APK leva as duas |
| RNF03 | Android 11 ou mais novo (`minSdk` 30) | Sim |
| RNF04 | Segredos (token do GitHub, chaves de API dos assistentes) só na pasta privada do app, com permissão só do dono | Sim |
| RNF05 | Atualizar a lógica sem mexer nas telas: o resto do app só conversa com a interface `LinuxEnvironment` | Sim (decisão 004) |
| RNF06 | Lógica de projetos, Git, assistentes de IA, banco de dados e tela virtual coberta por testes automáticos | Sim (285 testes) |

## Fora do escopo

- Publicação na Play Store (exige `targetSdk` alto, incompatível com a decisão 007).
- Programas gráficos pesados (OpenGL, vídeo): a tela virtual é só software.
- Banco na nuvem gerenciado pelo app (os programas se conectam direto).
- PostgreSQL local (dá para fazer à mão com `apk add postgresql`).
- Kotlin (não está nos pacotes do Alpine) e linguagens fora da RF17. Autocompletar só existe para Java.
