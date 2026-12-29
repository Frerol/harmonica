# Arquitetura

O Harmonica tem duas metades. O **núcleo**, em Rust, sabe falar com os serviços, montar a fila e produzir o som. O **app**, em Kotlin, desenha as telas e cuida do que só o Android oferece.

```
android/  (Kotlin, Compose)
   telas ── Navigator ── Core ── PlaybackService
                          │
                 bindings UniFFI + JNA
                          │
crates/mobile  (Rust)  objeto Sonora
   ├─ spotify, subsonic, …   os serviços
   ├─ logic, archive         a fila, as regras e o que fica em disco
   └─ engine, sound          decodificação e saída por AAudio
```

O `AGENTS.md` da raiz, herdado do Sonora, descreve cada crate do núcleo. Este documento trata do app.

## O app por arquivo

Os arquivos ficam em `android/app/src/main/kotlin/app/harmonica`.

| Arquivo | Papel |
| --- | --- |
| `HarmonicaApp.kt` | Cria o `Core` e inicia o serviço quando a música começa |
| `Core.kt` | Única porta para o núcleo; expõe o estado em `StateFlow` |
| `PlaybackService.kt` | Segundo plano, notificação, foco de áudio e botões de mídia |
| `Covers.kt` | Carrega capas e as guarda em memória e em disco |
| `Pages.kt` | Navegação e carregamento das páginas abertas |
| `MainActivity.kt` | Tema, estrutura da tela, permissão de rede local e login pelo navegador |
| `Screens.kt` | Biblioteca, busca, páginas e contas |
| `Player.kt` | Miniplayer, player em tela cheia e fila |
| `Parts.kt` | Componentes usados por várias telas |

`org/sonorahq/sonora/model/NativeHost.kt` fica em outro pacote de propósito. O núcleo exporta a função `attach` com esse nome completo, então o pacote e a classe não podem ser renomeados só no lado Kotlin.

## Como as partes conversam

**Início.** O `NativeHost.attach` entrega ao núcleo o contexto e as pastas do app. Isso precisa vir antes de `Sonora.start`, porque o núcleo lê as pastas de variáveis de ambiente. Depois, o `Core` restaura cada conta guardada.

**Do app para o núcleo.** Um toque na tela chama o `Core`, que chama o objeto `Sonora`. As funções do player respondem na hora com o estado esperado, para a tela reagir sem atraso.

**Do núcleo para o app.** O estado real chega depois, pela interface `Listener`, a partir de threads do núcleo. O `Core` o publica em `StateFlow`, e as telas e o serviço apenas observam.

**Bibliotecas.** O núcleo avisa que uma biblioteca mudou, mas não o quê. O `Core` espera 150 ms para juntar avisos seguidos e então lê todas as listas de novo.

**Páginas.** Cada página aberta é uma `Entry`, que guarda o que carregou. Voltar a ela não refaz o pedido. A pilha vive em um `ViewModel` e resiste à rotação da tela.

## Reprodução em segundo plano

Quem toca o som é o núcleo, não o Android. Por isso, o `PlaybackService` faz o que um player do sistema faria:

- mantém o processo vivo como serviço em primeiro plano e segura os bloqueios de CPU e Wi-Fi enquanto há música;
- pede o foco de áudio, pausa quando outro app o toma e retoma após interrupções curtas;
- pausa quando o fone é desconectado;
- publica uma `MediaSession`, usada pela notificação, pela tela de bloqueio e pelos botões de mídia.

A posição só é reenviada à `MediaSession` quando difere em mais de 1,5 s do que o sistema já calcula sozinho.

## Decisões

- **Capas passam pelo núcleo.** Ele verifica endereços e redirecionamentos e alcança servidores HTTP da rede local, o que o Android bloqueia por padrão para o código Kotlin.
- **O núcleo fica intocado.** Tudo o que é do Harmonica vive em `android/` e `docs/`, para [trazer atualizações](upstream.md) sem conflito.
- **Só Spotify e Subsonic aparecem.** O núcleo carrega outros serviços, mas o app só oferece os dois que são foco do projeto.
- **`showAccount` não é chamado.** Essa função do núcleo para a música ao trocar de conta, e aqui a troca só muda o que a tela mostra.
