# Privacidade

O Harmonica não tem servidor próprio, anúncios nem telemetria do projeto. Ele fala com os serviços em que você entra e com os servidores de imagem de onde eles tiram as capas.

## O que sai do aparelho

- **Spotify:** o login, as buscas, os pedidos de música e as mudanças que você faz, como curtir. O que você ouve também é informado ao serviço, como num player comum.
- **Subsonic:** o mesmo, apenas para o servidor que você configurou. Com um endereço `http://`, os dados trafegam sem criptografia. Fora da sua rede, use `https://` ou uma VPN.

## O que fica no aparelho

| Dado | Onde |
| --- | --- |
| Logins | `files/sonora/accounts` |
| Fila e estado | `files` |
| Biblioteca, capas e músicas ouvidas | `cache` |
| Registro de funcionamento | `cache/core.log` e os anteriores |

Essas pastas são privadas do app, e o Android impede que outros apps as leiam. Dentro delas, porém, **o login do Subsonic, com a senha, fica guardado sem uma criptografia própria do Harmonica**. Alguém com acesso root, ou com a depuração USB autorizada em um APK de depuração, consegue lê-lo. Prefira uma senha exclusiva para o servidor.

O app desativa o backup do Android, para que os logins não sejam copiados para a nuvem.

**Sair** em **Contas** apaga o login daquele serviço. Para apagar tudo, limpe os dados do app nas configurações do Android ou desinstale-o.

## Permissões

| Permissão | Para quê |
| --- | --- |
| `INTERNET` e `ACCESS_NETWORK_STATE` | Falar com os serviços |
| `ACCESS_LOCAL_NETWORK` | Alcançar um servidor em casa no Android 17 ou superior |
| `FOREGROUND_SERVICE` e `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Tocar com o app fora da tela |
| `WAKE_LOCK` | Não deixar o aparelho dormir no meio da música |

Só o acesso à rede local é perguntado, e apenas ao entrar no Subsonic. Você pode recusar se o servidor estiver na internet.
