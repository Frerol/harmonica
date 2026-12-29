# Roadmap

What [Sonora](https://github.com/sonorahq/sonora) can do on the desktop and Harmonica cannot yet, as far as Android allows it. It was drawn up on 2026-12-29, against Sonora 0.55.2 and what was on its main branch that day.

The order is a proposal, not a promise, and there are no dates. Each item says how much it takes:

- **S:** a control or a small section in a screen that exists.
- **M:** a new screen, or changes to several.
- **L:** several screens, or parts that depend on each other.

Everything in stages 1 to 4 has its functions in the Rust core already, so it is work on the app alone. Stage 5 needs changes in the core.

## 1. Everyday listening

| Feature | Services | Size |
| --- | --- | --- |
| Sleep timer, by minutes or at the end of the song | Both | S |
| Similar songs that go on after the queue ends (autoplay) | Both | S |
| Radio from a song, an album or a playlist | Both | S |
| Reorder the queue by dragging, and undo a removal | Both | M |
| Save and remove albums, playlists and artists | Both | S |
| Create, edit and delete playlists, and add songs to them | Both | L |
| Sort and filter the library | Both | M |

## 2. Discovery

| Feature | Services | Size |
| --- | --- | --- |
| Home page with what was played, added and suggested | Both | L |
| New releases of the artists you follow | Spotify | M |
| Browse by genre | Both | M |
| Listening history | Both | M |
| Whole artist page: all songs and releases, biography, similar artists | Both | M |
| More on an album page, such as other versions of it | Both | S |
| Song page with details, credits and similar songs, where the service has them | Both | M |

## 3. Player and lyrics

| Feature | Services | Size |
| --- | --- | --- |
| Lyrics options: text size, sources and their order, romanization | Both | M |
| Copy the lyrics | Both | S |
| Colors taken from the cover | Both | M |
| Spectrum visualizer | Both | M |
| Leave songs marked as made by AI out of the queue | Spotify | S |

## 4. Connections

| Feature | Services | Size |
| --- | --- | --- |
| Scrobbling to Last.fm, ListenBrainz, Libre.fm, Maloja and teal.fm | Both | M |
| Share links, and open Spotify links in the app | Both | M |
| Spotify Connect: play on another device from Harmonica | Spotify | M |
| Play through the official Spotify app when an account is refused audio keys | Spotify | M |
| Several accounts of one service, such as two Subsonic servers | Both | M |
| Choose which libraries of a server to show | Subsonic | S |
| Profiles with their public playlists, and on Spotify who follows whom | Both | M |
| Sonora Sessions: listen together with other people | Both | L |

Sessions follow the account the core has "on show", which Harmonica avoids on purpose, as [the architecture](architecture.md#decisions) explains. That has to be settled first.

## 5. Needs work in the core

Sonora has these on the desktop, but the core does not hand them to phone apps. They are best proposed to [sonora-core](https://github.com/sonorahq/sonora-core), so that Harmonica keeps [following it](upstream.md) without conflicts.

| Feature | Services | Size |
| --- | --- | --- |
| Internet radio stations kept on the server | Subsonic | M |
| Smart shuffle, which mixes suggestions into a playlist | Spotify | M |
| Create, rename and fill playlist folders | Spotify | M |
| Pin and unpin items, and show pinned albums and artists first | Spotify | S |
| Smart playlists made of rules | Subsonic | L |
| Join and start Spotify Jams | Spotify | L |

## Spotify and Subsonic together

These are Harmonica's own, not taken from Sonora. Both accounts are signed in at the same time already, and the queue takes songs of either, but every screen shows one service at a time. All of it is work on the app alone, in this order:

| Feature | Size |
| --- | --- |
| Search both services at once, with the icon of the service on each result | S |
| One library for both, with a filter for all, Spotify or Subsonic | M |
| Show a song, album or artist that both have only once, matched by name, artist and duration | L |
| Playlists with songs of both, kept in Harmonica alone since neither service can hold the other's | L |

## Along the way

- **Other languages.** Sonora speaks more than twenty and Harmonica only Brazilian Portuguese. The texts are written into the code, and moving them to Android's resources gets harder with every screen, so it is better done early. Size: M.

## Left out

**By choice**, since the project is about Spotify and Subsonic: YouTube Music, Apple Music, TIDAL, Deezer, SoundCloud, Jellyfin, Plex and files on the device, with what only they offer, such as comments, waveforms, SponsorBlock and tag editing.

**Because Android or the service does not allow it:**

- Lossless Spotify, which plays through Soloist, a program that does not exist for Android.
- Discord status, which goes through Discord's desktop app.

**Because it belongs to a desktop:** keyboard shortcuts, the command line, the mini player window and window layouts.
