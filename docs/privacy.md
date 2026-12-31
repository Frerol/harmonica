# Privacy

Harmonica has no server of its own, no ads and no telemetry. It talks to the services you sign in to, to the image servers their covers come from and, when you open the lyrics or download a song, to lyrics services.

## What leaves the device

- **Spotify:** the sign-in, searches, requests for music and changes you make, such as likes. What you listen to is also reported to the service, as with any ordinary player.
- **Deezer:** the same as with Spotify. You sign in on Deezer's own page, shown inside the app. Harmonica does not read what you type there. It keeps the session cookie the page sets and drops the rest once the sign-in is over.
- **YouTube Music:** the same as with Deezer, on Google's own page. The cookies the app keeps open your Google account, not YouTube Music alone. Without an account, searches and requests for music still go to YouTube. Now and then the app opens a page of YouTube out of sight, which proves to YouTube that a browser is there.
- **Subsonic:** the same, only to the server you set up. With an `http://` address, the data travels unencrypted. That includes any custom headers. Outside your own network, use `https://` or a VPN. Custom headers go to that server alone.
- **Lyrics:** while they are open, details of the playing song and of the next one, such as title, artist, album and duration, go to the lyrics sources that are on. By default those are your own server, Spotify, Unison, lrc.red, YouTube Music and LRCLIB. Apart from [downloads](#what-stays-on-the-device), nothing is sent while the lyrics are closed, and **Mostrar letras** (Show lyrics) in **Configurações** (Settings) turns them off altogether.

## What stays on the device

| Data | Where |
| --- | --- |
| Sign-ins | `files/sonora/accounts` |
| Queue, settings and state | `files` |
| Downloads, with their covers and lyrics | `files/offline` |
| Songs downloaded to an SD card | `Android/data/app.harmonica/files/downloads` on the card |
| Pinned playlists, and the order they and others were last played in | `shared_prefs` |
| Library, covers, lyrics and played songs | `cache` |
| Logs | `cache/core.log` and the ones before it |

These folders, except the one on the card, are private to the app, and Android keeps other apps from reading them. Within them, however, **the Subsonic sign-in, password and custom headers included, is stored without any encryption of its own**. The same goes for the sessions of Deezer and of Google, which open those accounts to whoever has them. Someone with root access, or with USB debugging authorized and a debug build installed, can read it. Prefer a password you use only for that server.

Downloaded songs cannot be opened by other apps. Those of Spotify, Deezer and YouTube Music are encrypted and play only in Harmonica, and there is no way to export them. Those of a Subsonic server are kept as the server sent them, inside the app's private folder. On an SD card, which can be read in another device, the songs of every service are encrypted, and the key, covers and lyrics stay in the internal storage. Songs kept because they played are encrypted for every service. The key lies in `files/offline` too.

Downloading a song also looks up its lyrics on the sources above, so that they are there without a network. That does not happen while **Mostrar letras** is off.

The app turns off Android's backup, so that sign-ins are not copied to the cloud.

**Sair** (Sign out) in **Configurações** (Settings) → **Serviços de streaming** (Streaming services) deletes that service's sign-in, but not its downloads. **Remover tudo** (Remove all), also in **Configurações**, deletes those of every account. To delete everything, clear the app's data in Android's settings or uninstall it.

## What other apps can see

Any app on the device can connect to Harmonica's player, without a permission and without asking you. Once connected, it can:

- read the title, artist, album, cover, duration and position of the current song;
- play, pause, skip and seek, also when Harmonica is closed, which starts it;
- start a playlist whose exact id it already knows.

It cannot see the library, the queue, the accounts or any sign-in.

Waze can also read which services you are signed in to, and the names, owners and covers of your playlists. On a device without Waze, an app that uses Waze's package name could read them too.

## Permissions

| Permission | Purpose |
| --- | --- |
| `INTERNET` | Talking to the services |
| `ACCESS_NETWORK_STATE` | Knowing whether there is a network and whether it is metered |
| `ACCESS_LOCAL_NETWORK` | Reaching a server at home on Android 17 and later |
| `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Playing while the app is off screen |
| `FOREGROUND_SERVICE_DATA_SYNC` | Downloading while the app is off screen |
| `WAKE_LOCK` | Keeping the device awake during playback and downloads |

Android asks you about local network access alone, and only when signing in to Subsonic. You can refuse it if your server is on the internet.
