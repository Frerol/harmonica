# Usage

The interface is in Brazilian Portuguese. This guide gives each label as it appears on screen, with its meaning in parentheses.

## Installing

Harmonica needs Android 8.0 or later on an arm64 device. Download the APK from the [releases](https://github.com/Frerol/harmonica/releases) and open it on the device. Android asks you to allow installs from the app you opened it with. The page of each release gives the SHA-256 of its APK, to check the download against.

The app does not update itself, so look for new versions there. Install a new one over the old one, which keeps your sign-ins and downloads.

Harmonica is not registered with Google's [developer verification](https://developer.android.com/developer-verification). In countries where that is enforced, Brazil among them since September 2026, Android refuses to install it that way. There are two ways around it:

- Turn on Android's advanced flow for unverified developers, following Google's instructions.
- Install over USB from a computer: `adb install harmonica-<version>.apk`.

A release and a debug build are separate apps, each with its own sign-ins and downloads.

## Signing in to Spotify

Every service is under **Configurações** (Settings) → **Serviços de streaming** (Streaming services), on a card of its own.

1. On the card of Spotify, tap **Entrar** (Sign in).
2. Approve it in the browser that opens. The app comes back to the front once the sign-in is done.

A Premium account is required. The sign-in happens on Spotify's own page, so Harmonica never sees your password.

## Signing in to Deezer

1. On the card of Deezer, tap **Entrar** (Sign in).
2. Sign in on Deezer's page, which opens inside the app. The line at the top says whose page it is. It closes by itself once you are through.
3. On a family plan, pick the profile to use.

Use your email and password. Google does not allow its sign-in in pages shown inside an app, and others may refuse it too. An account made that way can get a password on Deezer's site.

What you can hear, and in which quality, is up to your Deezer plan.

## Signing in to YouTube Music

1. On the card of YouTube Music, tap **Entrar** (Sign in).
2. Sign in on Google's page, which opens inside the app and closes by itself once you are through.
3. If you have several accounts or channels, pick the one to use.

**Usar modo convidado** (Use guest mode) skips the sign-in. You can search and play, but there is no library and no liking of songs.

## Signing in to Subsonic

1. On the card of Subsonic, tap **Adicionar** (Add) and fill in the server, username and password.
2. On Android 17 and later, allow access to the local network when the system asks. A server at home cannot be reached without it.

Include the protocol and the port in the address, as in `http://192.168.0.10:4533`. Without a protocol, the app uses `http://`. Prefer `https://` for a server exposed to the internet.

The app has been tested with Navidrome.

### Custom headers

A server behind a reverse proxy or a gateway, such as Cloudflare Access, may want headers of its own with every request. Tap **Adicionar cabeçalho** (Add header) under the password for each one, and fill in its name and its **Valor** (Value). For Cloudflare Access those are `CF-Access-Client-Id` and `CF-Access-Client-Secret`. A whole `Name: value` line pasted into either field is taken apart.

- They go with everything the app asks of the server: the sign-in, the library, covers, songs and downloads.
- They are never sent to another host, nor from `https://` down to `http://`. With headers set, a server that redirects its requests to another host does not work.
- `Host`, `Connection`, `Content-Length`, `Transfer-Encoding` and `Upgrade` cannot be set.
- To add or change them later, sign out and in again. Downloads stay.

## Listening

- Playlists pinned in Spotify's own app come first in **Playlists**, with a pin beside the owner. The one played last in Harmonica leads, and those not played here yet follow, the latest pin first. Plays in other apps do not count. Pull the list down to read new pins. Pinning itself is done in Spotify's app.
- Once you are signed in to more than one service, **Biblioteca** (Library) and **Busca** (Search) show them together. An icon on each item says where it is from. The button at the top shows the icon of the service on show, or a disc that reads **ALL** when it is every one of them, **Todos** (All) in the menu. Tap it to choose another one, and the app remembers the last choice. Changing it does not stop the music.
- With **Todos** chosen, the library is sorted by name, with the pinned playlists first. With one service chosen, it keeps the order of that service.
- The search takes from the results of each service in turn. If one cannot be searched, a line says so and the results of the others show all the same.
- A list with songs of several services plays as one queue, each song from its own service. What more than one has shows up once for each.
- Pull a library list down to refresh it.
- Tap a song to play the list from there on. The **…** menu, or a long press, shows the other options.
- Tap the player at the bottom to open the full screen. The queue stands beside it on wide screens. Elsewhere, the button at the top right (**Fila**, Queue) shows it.
- The shuffle button of the full-screen player turns shuffle on and off. For a playlist of Spotify there is a step in between, **Ordem aleatória inteligente** (Smart shuffle), shown by a spark in the icon. The page of such a playlist has a button with the same icon that starts it that way. Smart shuffle mixes songs Spotify suggests in with those of the playlist, and the queue marks them as **Recomendada** (Recommended). The playlist itself does not change. Starting an album, liked songs or anything of another service goes back to plain shuffle.
- After ten minutes on pause, the app ends its background service and the notification goes away.

## Control from other apps

Apps that look for media players on the device can find Harmonica, show the current song and control it: play, pause, next, previous and seek. If Harmonica is closed, they start it with the queue it had last.

- Waze, once modified to accept any audio app, also lists your playlists: a group for each service, with **Músicas curtidas** (Liked songs) first. A tap plays the whole list, shuffled if shuffle is on. This needs Android 9 or later.
- Other apps cannot browse the library. Choose the music in Harmonica.
- With no queue from before, play does nothing until you start music once.
- When neither app is on screen, Android may not let Harmonica start in the background. The music then plays without a notification, and stops when the other app disconnects. Start it with one of the two on screen to avoid that.

The official Waze only accepts the audio apps on its own list, and Harmonica is not on it.

What this lets other apps see is in the [privacy notes](privacy.md#what-other-apps-can-see).

## Sound quality and mobile data

The app follows the network Android is using. On a metered one, such as mobile data or a hotspot, it asks for smaller streams. These are the choices it starts with:

| Service | Wi-Fi | Metered network |
| --- | --- | --- |
| Spotify | Vorbis at 320 kbps | Vorbis at 160 kbps |
| Deezer | The best your plan has, up to FLAC at 24 bits | MP3 at 320 kbps, or the best your plan has below it |
| YouTube Music | AAC at 256 kbps with Premium, 128 kbps without | The same |
| Subsonic | The original file | Opus at up to 160 kbps, converted by the server |

To change them, open **Configurações** → **Reprodução** (Playback) → **Qualidade de streaming** (Streaming quality) and pick another one under **No Wi-Fi** (On Wi-Fi) or **Em dados móveis** (On mobile data) of each service. The song that is playing loads again where it is. The choices for Deezer do not depend on your plan: one that it does not include plays in the next lower quality it does.

A change of network applies from the next song that loads. The full-screen player shows what is playing under the progress bar.

The Subsonic server has to be able to convert to the format you choose. **Original** asks for no conversion. To treat a Wi-Fi network as metered, change it in that network's settings in Android.

## Downloads

- **Albums and playlists:** tap the download button under the name, on the left. Songs that join a downloaded playlist later are downloaded too, the next time the app is open.
- **Single songs:** choose **Baixar** (Download) in the **…** menu.
- **Liked songs:** use the button at the top of **Biblioteca** → **Baixadas** (Downloaded).

The app asks before it removes a download, and before it stops an album or playlist that has songs in already, since those go too. **Cancelar** (Cancel) in **Baixadas**, which stops everything on its way, asks as well.

**Baixadas** lists what is on the device and what is on its way, for the services chosen at the top. A check mark shows which songs are in. These play without a network, also when the app is opened without one.

Downloads use the Wi-Fi quality of each service and go on while the app is off screen. Android limits that to some hours a day. What is left waits and goes on the next time the app is open. From Android 13 on, no notification shows their progress, since the app does not ask for that permission. See **Baixadas** instead.

Under **Configurações** → **Reprodução** (Playback) → **Armazenamento** (Storage):

- **Baixar só no Wi-Fi** (Download on Wi-Fi only) is on at first, so downloads wait on mobile data.
- **Manter faixas tocadas** (Keep played tracks) keeps songs that played, so they need not load again. Turning it off deletes them.
- **Tamanho do cache** (Cache size) is how much those songs may take, 2 GB at first. The ones played longest ago go first. **Limpar** (Clear) deletes them all and leaves the downloads.
- **Guardar novos downloads em** (Keep new downloads in) chooses between **Armazenamento interno** (Internal storage) and **Cartão SD** (SD card). It shows on a device with a card in. A change counts for new downloads, and those already there stay where they are and go on playing. While the card is out, its songs need a network to play and downloads meant for it fail.
- **Remover tudo** (Remove all) deletes the downloads of every account, in both places. Put the card in first, or its songs stay on it.

Signing out does not delete downloads. Remove them first to free the space.

## Lyrics

Tap the microphone at the top of the full-screen player (**Letra**, Lyrics). The lyrics stand beside the song on wide screens and take its place elsewhere.

- The line that is sung is lit and stays in view. Where the source times single words, they light up one by one.
- Tap a line to play from there.
- Scroll freely: the lyrics go back to following the song four seconds after you let go.
- Lyrics without times are shown as plain text.
- The screen stays on while the lyrics are open and the music plays.

The source is named below the last line. Lyrics are looked up on several services, which [receive the song's details](privacy.md#what-leaves-the-device). To do without them, turn off **Configurações** → **Letras** (Lyrics) → **Mostrar letras** (Show lyrics).

## Equalizer and sound

**Configurações** → **Reprodução** (Playback) → **Equalizador** (Equalizer) has presets, ten bands, bass and treble. It acts on every service.

- Moving a band or choosing a preset turns the equalizer on. The switch at the top turns it off and keeps the curve.
- **Personalizada** (Custom) brings back the last curve you drew.
- **Evitar distorção** (Avoid distortion) lowers peaks that a boost would push over the limit.
- **Zerar tudo** (Reset all) flattens the bands, bass and treble.

Under **Som** (Sound), **Normalizar o volume** (Normalize volume) brings songs to a similar loudness, and **Sem pausa entre faixas** (No gap between songs) runs one song into the next.

## Known limitations

- **Little tested:** the app has been tried on one tablet with Android 17 and one phone with Android 13. Other devices, other versions of Android and mobile data have not been tried for real.
- **No lossless Spotify:** the best quality is Vorbis at 320 kbps. On the desktop, Sonora plays lossless through Soloist, a player by Spotify that does not exist for Android.
- **Refused Spotify accounts:** Spotify may deny audio keys to some accounts, even Premium ones. The core can play through the official app in that case, but Harmonica does not offer it yet.
- **One account per service:** only one Spotify account, one Deezer account, one YouTube Music account and one Subsonic server can be added.
- **Media buttons:** they work only after music has been started once since the app was opened, from it or from an app that controls it.

## Troubleshooting

### "Sem resposta do servidor" (No answer from the server)

The app could not connect, and the password was never checked. Look at these in order:

1. **The address**, with its protocol and port. It should open in a browser on the same device.
2. **The local network permission**, on Android 17 and later: Settings → Apps → Harmonica → Permissions.
3. **The network.** The device has to be on the server's network or connected to the VPN that leads to it, such as Tailscale.
4. **The firewall** of the machine that runs the server.

If the browser opens the address and Harmonica does not, the local network permission is the most likely cause.

### The server sent the app to another address

With custom headers set, this usually means that Cloudflare Access did not accept them and answered with its sign-in page. Look at these in Cloudflare's dashboard:

1. **The policy** of the application has to have the action **Service Auth** and include the service token. **Allow** still asks for a sign-in.
2. **The token** has not expired, and its ID, which ends in `.access`, and its secret are not swapped.
3. **The application** covers the address you typed, with its path.

### The music stops when the screen is off

Some manufacturers end apps in the background. In the app's battery settings, choose **Unrestricted**.

### Reading the logs

With the device connected over USB:

```sh
adb logcat -s Harmonica
```

The core keeps a more detailed log, which only a [debug build](building.md) lets you read:

```sh
adb shell run-as app.harmonica.debug cat cache/core.log
```

The log may contain your server's address and names of songs. Review it before publishing.
