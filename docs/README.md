# Compilei

IDE para Android, feita em Java, para programar, compilar e executar projetos Java direto no celular, com um ambiente Linux embutido no próprio app.

> **Status:** versão 0.11.0 (264 testes automáticos passando). Novidades: menu "+" no painel de arquivos (Novo arquivo, Nova pasta com subpastas, Importar do celular); importar projeto inteiro (pasta ou .zip) e arquivos soltos do celular, com .jar indo para lib/ (decisão 039); projetos Maven com pom.xml executam pelo Maven, que baixa as dependências (040); tela do Git refeita com estado, passo a passo, alterações com diff, histórico e erros explicados (041). Testado no emulador (0.11.0: Git do início ao push, Maven com Gson e commons-lang3, zip importado, pasta recursos/imagens). Falta conferir no celular arm64 e push num GitHub real com token. Antes: 0.10.0 trouxe janelas em Python/C/Lua, sudo/apt, tema na primeira abertura, Configurações e visual novo.

## Por que existe

Os apps de programação para Android são limitados ou dependem do navegador. A ideia é ter uma experiência mais próxima do VS Code, rodando localmente no celular.

O projeto também serve para estudar Android, Linux, compiladores, Git e documentação técnica.

## O que a IDE vai fazer

- **Editor de código:** Sora Editor, com cores de sintaxe, numeração de linhas, autocompletar e várias abas.
- **Projetos:** criar e abrir projetos, navegar pelos arquivos e gerenciar classes e pacotes.
- **Compilar e executar:** `javac` e `java` de verdade (OpenJDK), rodando dentro do ambiente Linux embutido.
- **Console:** saída do programa, erros e entrada pelo teclado.
- **Limite de memória:** configuração da memória máxima de cada programa executado (`-Xmx`).
- **Git:** init, add, commit, push, pull e clone, usando o git do Linux embutido.
- **Terminal Linux de verdade:** pseudo-terminal com cores, `vim`, `nano`, `top`, teclas extras (Esc, Tab, Ctrl, setas), copiar e colar e zoom por pinça (decisão 026).
- **Assistentes de IA:** Claude Code, Gemini CLI, Codex e OpenCode na interface original de cada um, dentro do terminal (decisão 027).
- **Banco de dados:** servidor MariaDB local e SQLite, com editor de SQL, resultados em grade e histórico. Os drivers JDBC vão para `lib/` do projeto (decisão 030).
- **Web:** projetos HTML/CSS/JS com servidor local e pré-visualização no editor (decisão 031).
- **Tela virtual com touchpad:** cursor próprio, cliques, arrastar e rolagem (decisão 029), e um atalho sempre visível para a Tela e a Página.
- **Temas:** Roxo (padrão), Verde e Claro (decisão 033).

## Arquitetura em uma frase

Um app Android nativo (a interface e o editor) que liga um **Linux Alpine via proot**, num serviço em primeiro plano. Compilação, execução, terminal, assistentes de IA e banco de dados acontecem dentro desse Linux, e os arquivos do projeto ficam numa pasta que os dois lados enxergam.

Mais detalhes: [requisitos](requirements.md), [arquitetura](architecture.md), [configuração e uso](setup.md) e [decisões](decisions.md).

## Tecnologias

| Componente | Tecnologia |
|---|---|
| Linguagem | Java |
| Plataforma | Android nativo |
| Interface | XML + Material Design |
| Editor | Sora Editor |
| Ambiente Linux | proot + Alpine Linux |
| Compilação Java | OpenJDK (dentro do Alpine) |
| Controle de versão | git (dentro do Alpine, decisão 019) |
| Terminal | terminal-view e terminal-emulator do Termux (decisão 026) |
| Banco de dados | MariaDB e SQLite (dentro do Alpine, decisão 030) |
| Build do app | Gradle |
| Build na nuvem | GitHub Actions |
| Documentação | Javadoc + Markdown |

## Roteiro

A ordem prioriza o que pode inviabilizar o projeto. A parte arriscada vem primeiro, as telas bonitas depois.

0. **Teste técnico:** app mínimo que baixa o Alpine, liga o proot, compila um `Hello World` com `javac` e mostra a saída na tela. *Se isso não funcionar, o resto do plano muda.*
1. **Base do app:** projeto Android configurado e APK gerado pelo GitHub Actions, instalado no celular.
2. **Projetos e arquivos:** explorador de arquivos, criação de classes e pacotes.
3. **Editor:** integração com o Sora Editor.
4. **Compilar e executar:** console com saída, erros, entrada pelo teclado e limite de memória.
5. **Git:** operações com o git do Linux embutido (decisão 019).
6. **Terminal:** shell no Alpine com pseudo-terminal (decisão 026).
7. **Assistentes de IA:** instalação e execução dentro do Alpine (decisão 027).
8. **Polimento:** testes e documentação de arquitetura.

Fases 0 e 2 a 8 estão feitas (com as ressalvas de [`requirements.md`](requirements.md)). A fase 1 (APK pelo GitHub Actions): o workflow está escrito em `.github/workflows/build.yml` (decisão 034), mas ainda não rodou no GitHub.

## Limitações conhecidas

- **Distribuição por APK direto, fora da Play Store,** pelo menos no início (ver decisão 007).
- **O Android 12+ pode encerrar processos** do ambiente Linux em situações de pouca memória ou uso intenso.
- **O proot tem custo de desempenho:** ele é mais lento que um Linux nativo.
- **O primeiro uso exige internet** para baixar o Alpine e o OpenJDK.
- **Notificações:** para ver a notificação "Linux ativo" e o botão "Parar tudo", é preciso permitir notificações (o app avisa na primeira vez).
- **Na tela virtual, as janelas não têm barra de título.**

## Estrutura do repositório

```
Linha/                 (pasta do projeto; o app se chama Compilei)
├── app/
│   └── src/
│       ├── main/java/com/example/linha/{linux,project,vnc,ui}
│       ├── main/jniLibs/     proot, loader e bibliotecas (arm64-v8a e x86_64)
│       └── test/             testes unitários
├── .github/workflows/     build.yml (testes e APK de depuração)
├── docs/
│   ├── README.md
│   ├── requirements.md
│   ├── architecture.md
│   ├── setup.md
│   └── decisions.md
├── gradle/
├── README.md
├── THIRD_PARTY_NOTICES.md
└── build.gradle.kts
```

O pacote Java e o `applicationId` continuam `com.example.linha` (decisão 032).

## Autor

Jean Rosário Cunha · [github.com/jean-cunha](https://github.com/jean-cunha)
