# Configuração e uso

## Compilar o app

Precisa de JDK 17 ou mais novo e do Android SDK (o Android Studio instala os dois).

```bash
./gradlew assembleDebug
```

O APK sai em `app/build/outputs/apk/debug/app-debug.apk`. Para rodar os testes:

```bash
./gradlew testDebugUnitTest
```

O `targetSdk` é 28 de propósito (decisão 007). O Android Studio vai reclamar disso; é esperado.

## Instalar no celular

1. Copie o APK para o celular e abra.
2. Libere a instalação de apps desta fonte quando o Android pedir.
3. O Play Protect pode avisar que o app é de uma versão antiga do Android. Toque em instalar mesmo assim.
4. Abra o Compilei e toque em "Preparar ambiente". O download é de cerca de 100 MB: use Wi‑Fi.

Para atualizar, instale o APK novo por cima. O Linux, o JDK e os projetos continuam no celular.

## Primeiro uso

| O que | Onde | Download |
|---|---|---|
| Linux e JDK | tela inicial | ~100 MB |
| Tela virtual (Swing/AWT) | ao executar o primeiro programa com janela | ~40 MB |
| Git | ao abrir a tela Git pela primeira vez | poucos MB |
| Python, C/C++, Node.js, Go, Lua | ao executar o primeiro arquivo dessa linguagem | varia; o Go é o maior |
| Assistentes de IA | editor → ícone de brilho (IA) | Claude Code ~180 MB (400 MB em disco); os outros ~60 MB com o Node.js |
| Banco de dados | ⋮ → Banco de dados → Ligar | ~30 MB (MariaDB e SQLite) |
| Servidor Web | ao executar o primeiro projeto Web | menos de 1 MB |

Depois de instalados, só o Git remoto, os assistentes de IA e o `apk add` precisam de internet.

## Git com GitHub

1. No GitHub, crie um token em Settings → Developer settings → Personal access tokens, com acesso ao repositório.
2. No app: Git → ⋮ → "Token do GitHub" e informe usuário e token.
3. Git → ⋮ → "Identidade" e informe nome e e-mail dos commits.
4. Git → "Remoto" e cole o endereço `https://github.com/usuario/repo.git`, depois "Push".

O token fica na pasta privada do app. Para repositórios públicos, o clone não precisa de token.

## Assistentes de IA

No editor, toque no ícone de IA (ou ⋮ → Assistentes de IA). Cada cartão tem Instalar, Abrir e Remover. Abrir roda a ferramenta no terminal, na pasta do projeto.

- **Claude Code:** digite `/login` para entrar com a assinatura (Pro ou Max). O link do navegador aparece no terminal: use ⋮ → Abrir link, entre na conta, copie o código e cole no terminal (toque longo → Colar).
- **Gemini CLI:** entre com a conta Google (o link aparece no terminal) ou use uma chave de API. Tem uso grátis.
- **Codex:** entra com a conta do ChatGPT por código no navegador (`codex login --device-auth`) ou com uma chave de API.
- **OpenCode:** rode `opencode auth login` para escolher o provedor.
- **Chave de API (opcional):** ⋮ no cartão → Chave de API. Fica só neste celular, na pasta privada do app.

## Tela virtual

Programas Swing/AWT abrem numa tela de pelo menos 1024x768, mostrada inteira. O mouse funciona como um touchpad: um dedo move o cursor, um toque é um clique, dois toques são um duplo clique, toque e arraste é arrastar, e dois dedos movendo rolam a página. Dois dedos descendo e subindo rápido dão o clique direito. Pinça dá zoom; o botão de quadrado volta para a tela inteira. O botão do mouse na barra da tela troca para o modo de toque direto. O atalho "Tela" na barra de status volta para a tela quando ela está escondida.

## Notificação "Linux ativo"

Enquanto algo roda no Linux, o app mostra uma notificação fixa com o botão "Parar tudo". Ela mantém o programa rodando quando você troca de app. Na primeira vez o app pergunta se você quer permitir notificações; se negar, tudo funciona, mas a notificação fica escondida. Para mudar depois: Configurações do Android → Apps → Compilei → Notificações.

## Se o Android encerrar os processos

A partir do Android 12, o sistema pode matar processos filhos de apps em situações de pouca memória. Sintomas: o programa some no meio da execução ou o terminal fecha sozinho.

- Android 14 ou mais novo: Opções do desenvolvedor → "Desativar restrições de processos filhos" (o nome varia por fabricante).
- Android 12 e 13: pelo computador, com o celular em depuração USB:

```bash
adb shell "settings put global settings_enable_monitor_phantom_procs false"
```

(Esses ajustes seguem a documentação geral do Android e não foram testados neste projeto.)

## Problemas comuns

| Sintoma | Causa e solução |
|---|---|
| "Failed to mark memory page as executable" ao rodar Java | Era o OpenJDK 21 no proot. O app usa o 17; se aparecer, tente de novo e avise (decisão 016) |
| "DNS: transient error" ao instalar pacotes | Falha de rede passageira. Tente de novo |
| `class X is public, should be declared in a file named X.java` | O nome da classe tem de ser igual ao do arquivo. Use Renomear no explorador |
| `HeadlessException` | O projeto não importou Swing/AWT de forma que o app detectasse. Confira os `import javax.swing…` |
| Commit com "missing blob" | Versão antiga do app sem `core.createObject rename`. Atualize o app e refaça o repositório |
| `git pull` diz "refusing to merge unrelated histories" | Corrigido: o pull já usa `--allow-unrelated-histories`. Se houver conflito, abra os arquivos com `<<<<<<<`, escolha o que fica, apague as marcas e faça um Commit |
| Go demora na primeira compilação | Normal: ele monta o cache. As próximas execuções são rápidas |
| Programa C não mostra a pergunta antes de ler | Já tratado: o app desliga o buffer da saída |
| O login do assistente pede navegador | Use ⋮ → Abrir link, entre na conta e cole o código no terminal com toque longo → Colar |
| A notificação continua depois de sair do terminal | A sessão segue aberta de propósito. Use ⋮ → Encerrar sessão ou digite `exit` |
| A página Web não abre | Confira se o Executar está rodando (o servidor para quando o programa para) |
| O MariaDB não liga | Toque em "Ver registro" na tela do banco de dados. Na primeira vez a instalação demora |

## O Linux do app: Alpine

**Por que Alpine** e não Ubuntu ou Fedora: ele é pequeno (alguns MB), sobe rápido no proot e tem o OpenJDK (decisão 005).

**Instalar programas** pelo terminal:

```bash
apk add <pacote>      # instalar
apk search <nome>     # procurar
apk del <pacote>      # remover
```

Para buscar pacotes: pkgs.alpinelinux.org (ramo v3.24). Exemplos: `apk add vim nano htop bash`, `apk add py3-pymysql`, `apk add postgresql-client`. No terminal, ⋮ → "Instalar vim, nano, htop e bash" faz o primeiro.

**musl:** o Alpine usa a musl e não a glibc. Programas compilados só para glibc podem não rodar. Tente o pacote do Alpine, a versão "musl" do programa ou `apk add gcompat` (nem sempre funciona).

**O que baixa na primeira vez de cada recurso:**

| Recurso | Tamanho aproximado |
|---|---|
| Node.js e npm, com os assistentes de IA que vêm do npm | 60 MB |
| MariaDB e SQLite | 30 MB |
| Servidor Web (`busybox-extras`) | menos de 1 MB |
