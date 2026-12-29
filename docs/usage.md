# Usage

The interface is in Brazilian Portuguese. This guide gives each label as it appears on screen, with its meaning in parentheses.

## Signing in to Spotify

1. Open **Contas** (Accounts) and tap **Entrar no Spotify** (Sign in to Spotify).
2. Approve it in the browser that opens. The app comes back to the front once the sign-in is done.

A Premium account is required. The sign-in happens on Spotify's own page, so Harmonica never sees your password.

## Signing in to Subsonic

1. Open **Contas** and fill in the server, username and password.
2. On Android 17 and later, allow access to the local network when the system asks. A server at home cannot be reached without it.

Include the protocol and the port in the address, as in `http://192.168.0.10:4533`. Without a protocol, the app uses `http://`. Prefer `https://` for a server exposed to the internet.

The app has been tested with Navidrome.

## Listening

- The switch at the top of **Biblioteca** (Library) and **Busca** (Search) changes the account. Changing it does not stop the music.
- Pull a library list down to refresh it.
- Tap a song to play the list from there on. The **…** menu, or a long press, shows the other options.
- Tap the player at the bottom to open the full screen. The queue stands beside it on wide screens. Elsewhere, use the button at the top right.
- After ten minutes on pause, the app ends its background service and the notification goes away.

## Known limitations

- **Mobile data:** the app does not yet tell the core when a network is metered. Music is requested at the Wi-Fi quality, the highest available, and may use a lot of data.
- **No lossless Spotify:** the best quality is Vorbis at 320 kbps. On the desktop, Sonora plays lossless through Soloist, a player by Spotify that does not exist for Android.
- **Refused Spotify accounts:** Spotify may deny audio keys to some accounts, even Premium ones. The core can play through the official app in that case, but Harmonica does not offer it yet.
- **One account per service:** only one Spotify account and one Subsonic server can be added.
- **Media buttons:** they work only after music has been started once from the app since it was opened.

## Troubleshooting

### "Sem resposta do servidor" (No answer from the server)

The app could not connect, and the password was never checked. Look at these in order:

1. **The address**, with its protocol and port. It should open in a browser on the same device.
2. **The local network permission**, on Android 17 and later: Settings → Apps → Harmonica → Permissions.
3. **The network.** The device has to be on the server's network or connected to the VPN that leads to it, such as Tailscale.
4. **The firewall** of the machine that runs the server.

If the browser opens the address and Harmonica does not, the local network permission is the most likely cause.

### The music stops when the screen is off

Some manufacturers end apps in the background. In the app's battery settings, choose **Unrestricted**.

### Reading the logs

With the device connected over USB and a debug APK installed:

```sh
adb shell run-as app.harmonica cat cache/core.log
adb logcat -s Harmonica
```

The log may contain your server's address and names of songs. Review it before publishing.
