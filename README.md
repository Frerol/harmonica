# Harmonica

Um player de música para Android que junta o **Spotify** e o seu **servidor Subsonic** (Navidrome e compatíveis) em um só app, para tablet e celular.

O Harmonica é um fork **não oficial** do [sonora-core](https://github.com/sonorahq/sonora-core), o núcleo em Rust do [Sonora](https://github.com/sonorahq/sonora). O núcleo cuida dos serviços, da fila e do áudio. A interface Android, em Kotlin e Jetpack Compose, é própria deste projeto. Ele não é mantido nem endossado pela equipe do Sonora, pelo Spotify ou pelo Subsonic.

> [!WARNING]
> **O projeto está em fase inicial.** Ainda não há versão para download: para usar, é preciso [compilar](docs/compilar.md). Coisas podem quebrar ou mudar sem aviso.

## O que já funciona

- Login no Spotify e em um servidor Subsonic, com as duas contas abertas ao mesmo tempo
- Biblioteca com playlists, músicas, álbuns e artistas
- Busca por músicas, álbuns, artistas e playlists
- Páginas de álbum, playlist e artista
- Player em tela cheia, com fila, ordem aleatória e repetição
- Reprodução em segundo plano, com controles na notificação e botões de mídia
- Layout para tablet, celular e celular deitado, com as cores do sistema no Android 12 ou superior

## O que ainda falta

- Downloads para ouvir offline
- Letras
- Equalizador e ajustes de qualidade
- Economia de dados na rede móvel ([detalhes](docs/uso.md#limitações-conhecidas))
- Interface em outros idiomas
- Uma versão assinada para instalar

A lista mostra o que falta, não uma ordem nem uma promessa de datas.

## Requisitos

- Android 8.0 ou superior, em aparelho arm64
- Para o Spotify, uma conta **Premium**
- Para o Subsonic, um servidor que o aparelho consiga acessar

## Documentação

| Documento | Conteúdo |
| --- | --- |
| [Uso](docs/uso.md) | Entrar nas contas, limitações e solução de problemas |
| [Compilar](docs/compilar.md) | Preparar o ambiente, gerar e instalar o app |
| [Arquitetura](docs/arquitetura.md) | Como o app e o núcleo se dividem e conversam |
| [Privacidade](docs/privacidade.md) | O que fica no aparelho, o que sai dele e as permissões |
| [Acompanhar o Sonora](docs/upstream.md) | Trazer as atualizações do sonora-core |
| [Contribuir](CONTRIBUTING.md) | Relatar problemas e propor mudanças |

## Uso responsável

O Harmonica toca o que a sua conta já dá direito de ouvir. Assim como o Sonora, ele não serve para contornar assinaturas nem para extrair, converter ou distribuir conteúdo protegido, e recursos com esse fim não serão aceitos.

O acesso ao Spotify é feito por um cliente não oficial. Ele pode parar de funcionar a qualquer momento e pode contrariar os termos do serviço. O uso é por sua conta.

## Licença e créditos

Distribuído sob a [GNU General Public License v3.0 ou posterior](COPYING), a mesma do Sonora.

- [Sonora](https://github.com/sonorahq/sonora) e [sonora-core](https://github.com/sonorahq/sonora-core), dos colaboradores do Sonora: todo o núcleo
- [Lucide](https://lucide.dev): a maior parte dos ícones ([licença](android/licenses/lucide.txt))

Spotify, Subsonic e Navidrome são marcas ou projetos de seus respectivos donos.
