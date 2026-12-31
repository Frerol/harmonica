# Harmonica

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/svg/harmonica-horizontal-fundo-escuro.svg">
  <img src="brand/svg/harmonica-horizontal-fundo-claro.svg" alt="The Harmonica logo" height="96">
</picture>

A music player for Android that brings **Spotify**, **Deezer**, **YouTube Music** and your own **Subsonic server** (Navidrome and compatible ones) together in one app, for tablets and phones.

Harmonica is an **unofficial** fork of [sonora-core](https://github.com/sonorahq/sonora-core), the Rust core of [Sonora](https://github.com/sonorahq/sonora). The core handles the services, the queue and the sound. The Android interface, written in Kotlin and Jetpack Compose, is this project's own. It is not maintained or endorsed by the Sonora team, Spotify, Deezer, YouTube or Subsonic.

> [!WARNING]
> **This is an alpha.** Things may break or change without notice, and an update may ask you to sign in or download your music again.

**[Download the latest alpha](https://github.com/Frerol/harmonica/releases)** and see [how to install it](docs/usage.md#installing).

## What works

- Signing in to Spotify, to Deezer, to YouTube Music and to a Subsonic server, with all accounts open at once
- Custom headers for a Subsonic server behind a proxy that asks for them
- One library of playlists, songs, albums and artists for all services, or for one of them
- Search across songs, albums, artists and playlists of all services at once
- Album, playlist and artist pages
- A full-screen player with the queue, shuffle and repeat
- Spotify's smart shuffle, which mixes suggestions into a playlist
- Background playback, with controls in the notification and media buttons
- Control from other apps that connect to Android media players
- Downloads for offline listening: songs, albums, playlists and liked songs, in the internal storage or on an SD card
- Lyrics that follow the song line by line, or word by word where a source times them so
- A ten-band equalizer with presets, bass and treble
- Sound quality for each service, chosen separately for Wi-Fi and mobile data
- Layouts for tablets, phones and phones on their side, in the dark orange of the logo, with a dark and a light theme that follow the system

## What is missing

Sonora does much more on the desktop: a home page, playlist editing, radio, scrobbling and listening together, among others. The [roadmap](docs/roadmap.md) lists what could come to Android and in which order. The interface is only in Brazilian Portuguese for now.

## Requirements

- Android 8.0 or later on an arm64 device
- For Spotify, a **Premium** account
- For Deezer, an account with an email and password
- For YouTube Music, a Google account, or none to only search and play
- For Subsonic, a server the device can reach

## Documentation

| Document | Contents |
| --- | --- |
| [Usage](docs/usage.md) | Installing, signing in, known limitations and troubleshooting |
| [Building](docs/building.md) | Setting up the tools, building and installing the app |
| [Architecture](docs/architecture.md) | How the app and the core are split and talk to each other |
| [Privacy](docs/privacy.md) | What stays on the device, what leaves it, and permissions |
| [Roadmap](docs/roadmap.md) | What Sonora has that Harmonica does not have yet |
| [Following Sonora](docs/upstream.md) | Bringing in updates from sonora-core |
| [Contributing](CONTRIBUTING.md) | Reporting problems and proposing changes |

## Responsible use

Harmonica plays what your account already entitles you to hear. Like Sonora, it is not a tool for getting around subscriptions or for extracting, converting or distributing protected content, and features to that end will not be accepted.

Spotify, Deezer and YouTube Music are reached through unofficial clients. They may stop working at any time and may be against the services' terms. Use them at your own risk.

## License and credits

Released under the [GNU General Public License v3.0 or later](COPYING), like Sonora.

- [Sonora](https://github.com/sonorahq/sonora) and [sonora-core](https://github.com/sonorahq/sonora-core), by the Sonora contributors: the whole core
- [Lucide](https://lucide.dev): most of the icons ([license](android/licenses/lucide.txt))
- [Simple Icons](https://simpleicons.org) and Sonora: the marks of the services ([notes](android/licenses/services.txt))

Spotify, Deezer, YouTube Music, Subsonic and Navidrome are trademarks or projects of their respective owners.
