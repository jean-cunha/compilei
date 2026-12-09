# Compilei

**Compilei is an Android IDE that runs a real Linux (Alpine, through proot) inside the app. You write, compile and run code in Java, Python, C, C++, JavaScript, Go, Lua and Web projects on the phone itself, with a real terminal, AI assistants, a local database and Git.**

O Compilei é uma IDE para Android. Ele leva um Linux de verdade (Alpine, com proot) dentro do app, para escrever, compilar e rodar programas no próprio celular.

## O que faz

- Editor com cores, abas que voltam como estavam e árvore do projeto inteiro.
- Compila e roda Java, Python, C, C++, JavaScript, Go, Lua e projetos Web (HTML/CSS/JS).
- Terminal de verdade (pseudo-terminal): cores, vim, nano, top, teclas extras, copiar e colar, zoom.
- Assistentes de IA no terminal: Claude Code, Gemini CLI, Codex e OpenCode.
- Banco de dados local: MariaDB (compatível com MySQL) e SQLite, com editor de SQL e resultados em grade. Drivers JDBC vão para `lib/`.
- Tela virtual para programas gráficos (Swing), com mouse em modo touchpad.
- Git: clonar, commit, histórico, push e pull.
- Temas Roxo (padrão), Verde e Claro.

## Capturas de tela

<table>
  <tr>
    <td align="center"><img src="docs/img/00-boas-vindas.png" width="260" alt="Tela de boas-vindas com escolha de tema e preparo do Linux"><br>Boas-vindas</td>
    <td align="center"><img src="docs/img/01-projetos.png" width="260" alt="Lista de projetos"><br>Projetos</td>
    <td align="center"><img src="docs/img/02-editor.png" width="260" alt="Editor com a árvore de arquivos"><br>Editor e arquivos</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/img/03-spring-boot.png" width="260" alt="Projeto Spring Boot rodando com a página na prévia"><br>Spring Boot com prévia</td>
    <td align="center"><img src="docs/img/04-terminal.png" width="260" alt="Terminal com Alpine Linux, Python, Java e gcc"><br>Terminal</td>
    <td align="center"><img src="docs/img/05-janela.png" width="260" alt="Programa Python com tkinter na tela virtual"><br>Janela gráfica (tkinter)</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/img/06-git.png" width="260" alt="Tela do Git com alterações, commit, push e pull"><br>Git</td>
    <td align="center"><img src="docs/img/07-config.png" width="260" alt="Configurações com escolha de tema"><br>Configurações</td>
    <td align="center"><img src="docs/img/08-tema-claro.png" width="260" alt="Lista de projetos no tema Claro"><br>Tema Claro</td>
  </tr>
</table>

## Requisitos

- Android 11 ou mais novo.
- Celular ou emulador arm64 ou x86_64.
- Internet no primeiro uso (baixa o Linux e os pacotes).

## Instalação

- Pelo APK das **Releases** do GitHub; ou
- pelo APK do **Actions** (artefato `compilei-debug` de uma execução do workflow `Build`).

Habilite "instalar apps de fontes desconhecidas" para o navegador ou o gerenciador de arquivos que abrir o APK.

## Como compilar

```bash
./gradlew assembleDebug
```

O APK sai em `app/build/outputs/apk/debug/`. Para rodar os testes: `./gradlew testDebugUnitTest`.

## Estrutura

- `app/src/main/java/com/example/linha/linux`: o Linux (proot), o serviço em primeiro plano e o terminal.
- `app/src/main/java/com/example/linha/project`: projetos, linguagens, Git, banco de dados, assistentes de IA.
- `app/src/main/java/com/example/linha/ui`: as telas.
- `app/src/main/java/com/example/linha/vnc`: a tela virtual.
- `docs/`: documentação.

O pacote e o `applicationId` continuam `com.example.linha`, para não apagar os dados de quem já instalou.

## Documentação

- [Visão geral](docs/README.md)
- [Requisitos](docs/requirements.md)
- [Arquitetura](docs/architecture.md)
- [Decisões](docs/decisions.md)
- [Preparação do ambiente](docs/setup.md)

## Licenças de terceiros

Veja [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Licença

Copyright (C) 2026 Jean Rosário Cunha

O Compilei é software livre: você pode redistribuí-lo e modificá-lo sob os termos da **GNU General Public License, versão 3** ou (a seu critério) qualquer versão posterior, publicada pela Free Software Foundation. Veja o arquivo [LICENSE](LICENSE).

Ele é distribuído na esperança de ser útil, mas **sem nenhuma garantia**, nem mesmo a garantia implícita de comerciabilidade ou de adequação a um uso específico.

Os componentes de terceiros mantêm as licenças próprias, listadas em [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Autor

Jean Rosário Cunha · [github.com/jean-cunha](https://github.com/jean-cunha)
