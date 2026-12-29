# Uso

## Entrar no Spotify

1. Abra **Contas** e toque em **Entrar no Spotify**.
2. Autorize no navegador que se abre. O app volta para a frente quando o login termina.

É preciso ter uma conta Premium. O login acontece na página do Spotify, então o Harmonica não vê a sua senha.

## Entrar no Subsonic

1. Abra **Contas** e preencha servidor, usuário e senha.
2. No Android 17 ou superior, permita o acesso à rede local quando o sistema pedir. Sem isso, um servidor em casa não pode ser alcançado.

Inclua o protocolo e a porta no endereço, por exemplo `http://192.168.0.10:4533`. Sem o protocolo, o app usa `http://`. Prefira `https://` se o servidor estiver exposto na internet.

O app foi testado com o Navidrome.

## Ouvir

- O seletor no topo da **Biblioteca** e da **Busca** troca de conta. Trocar não interrompe a música.
- Puxe uma lista da biblioteca para baixo para atualizá-la.
- Toque em uma faixa para tocar a lista a partir dela. O menu **…**, ou um toque longo, mostra as outras opções.
- Toque no player da parte de baixo para abrir a tela cheia. Em telas largas, a fila fica ao lado. Nas demais, use o botão no canto superior direito.
- Depois de dez minutos em pausa, o app encerra o serviço em segundo plano e a notificação some.

## Limitações conhecidas

- **Dados móveis:** o app ainda não informa ao núcleo quando a rede é tarifada. A música é pedida na mesma qualidade do Wi-Fi, que é a mais alta disponível, e pode gastar bastante franquia.
- **Spotify sem lossless:** a qualidade máxima é Vorbis a 320 kbps. No desktop, o Sonora toca em lossless pelo Soloist, um player do Spotify que não existe para Android.
- **Contas do Spotify recusadas:** o Spotify pode negar as chaves de áudio a algumas contas, mesmo Premium. O núcleo prevê tocar pelo app oficial nesse caso, mas o Harmonica ainda não oferece isso.
- **Uma conta por serviço:** só é possível ter uma conta do Spotify e um servidor Subsonic.
- **Botões de mídia:** só passam a valer depois do primeiro **Tocar** desde que o app foi aberto.

## Solução de problemas

### "Sem resposta do servidor"

O app não conseguiu se conectar, e a senha nem chegou a ser verificada. Confira nesta ordem:

1. **O endereço**, com protocolo e porta. Ele deve abrir no navegador do mesmo aparelho.
2. **A permissão de rede local**, no Android 17 ou superior: Configurações → Apps → Harmonica → Permissões.
3. **A rede.** O aparelho precisa estar na rede do servidor ou ligado à VPN que leva até ele, como o Tailscale.
4. **O firewall** da máquina onde o servidor roda.

O navegador abre o endereço, mas o Harmonica não? É quase sempre a permissão de rede local.

### A música para com a tela apagada

Alguns fabricantes encerram apps em segundo plano. Nas configurações de bateria do app, escolha a opção **Sem restrições**.

### Ler os registros

Com o aparelho conectado por USB e um APK de depuração:

```sh
adb shell run-as app.harmonica cat cache/core.log
adb logcat -s Harmonica
```

O registro pode conter o endereço do seu servidor e nomes de músicas. Revise antes de publicar.
