# Architecture

Harmonica has two halves. The **core**, in Rust, knows how to talk to the services, build the queue and produce the sound. The **app**, in Kotlin, draws the screens and takes care of what only Android offers.

```
android/  (Kotlin, Compose)
   screens ── Navigator ── Core ── PlaybackService, DownloadService
                            │
                   UniFFI bindings + JNA
                            │
crates/mobile  (Rust)  the Sonora object
   ├─ spotify, subsonic, …   the services
   ├─ logic, archive         the queue, the rules and what is kept on disk
   └─ engine, sound          decoding and output through AAudio
```

The second part of the root [`AGENTS.md`](../AGENTS.md), inherited from Sonora, describes each crate of the core. This document is about the app.

## The app, file by file

The files are in `android/app/src/main/kotlin/app/harmonica`.

| File | Role |
| --- | --- |
| `HarmonicaApp.kt` | Creates `Core` and starts the services when music or a download begins |
| `Core.kt` | The only door to the core; exposes state as `StateFlow` |
| `PlaybackService.kt` | Background playback, notification, audio focus and media buttons |
| `Connection.kt` | Tells the core whether there is a network and whether it is metered |
| `DownloadService.kt` | Keeps the process alive while songs download |
| `DownloadsView.kt` | The downloads list, button and storage settings |
| `Covers.kt` | Loads covers and keeps them in memory and on disk |
| `Merge.kt` | Makes one library and one list of results out of those of several accounts |
| `Pages.kt` | Navigation and loading of open pages |
| `MainActivity.kt` | Theme, screen structure, local network permission and browser sign-in |
| `Theme.kt` | The colors and the logo |
| `Screens.kt` | Library, search, detail pages and the page of the services |
| `SignIn.kt` | Sign-in pages of services shown in the app, and the choice of a profile |
| `Minter.kt` | The hidden page that makes the tokens YouTube asks for |
| `Settings.kt` | Settings and the equalizer |
| `Player.kt` | Mini player, full-screen player and queue |
| `LyricsView.kt` | The lyrics and how they follow the song |
| `Parts.kt` | Components several screens share |

`org/sonorahq/sonora/model/NativeHost.kt` is in another package on purpose. The core exports its `attach` function under that full name, so the package and the class cannot be renamed on the Kotlin side alone.

## How the parts talk

**Startup.** `NativeHost.attach` hands the core the app's context and folders. It has to come before `Sonora.start`, because the core reads the folders from environment variables. `Core` then restores every account that was kept.

**From the app to the core.** A tap calls `Core`, which calls the `Sonora` object. The player's functions answer at once with the expected state, so the screen reacts without delay.

**From the core to the app.** The actual state follows through the `Listener` interface, on threads of the core. `Core` publishes it as `StateFlow`, and the screens and the services only watch.

**Libraries.** The core says that a library changed, but not what changed. `Core` waits 150 ms to gather a burst of notices and then reads every list again. It keeps one library for each account, and its `view` flow joins those on show into the one the screens draw. The sorting that takes happens there, off the main thread, and in `kept` for the downloads.

**Search.** `Core` asks every account on show at the same time and joins what they found whenever one of them answers. The core stops the search before in the same account alone, so the two do not cut each other short.

**Mixed lists.** A list with songs of one account starts through `play` or `playCollection`. One with songs of several goes through `playMixed`, which names the account of each song.

**Network.** `Connection` reports every change of network. The core uses it to choose the quality of the next song and to ask again for accounts it could not reach. Its own default for metered networks still sends a Subsonic server's original files, so `Core` sets smaller streams once, on the first launch.

**Lyrics.** `Core.lyrics` is a flow, because the core tells a first find early and may replace it with a better one. The lookup runs only while the lyrics are open. The core reports the position every half second, so `LyricsView` reckons it in between to follow single words.

**Downloads.** The core queues, fetches, resumes and stores them. It says that something changed or progressed, and `Core` reads the lists again at a limited pace. `DownloadService` only runs while something can move: it stops when all is in or when the rest waits for a network. `Core` finds the SD card, keeps the choice of place and tells the core both. The core looks for a song in both places and writes to the chosen one.

**Pages.** Each open page is an `Entry`, which holds what it loaded. Going back to it makes no new request. The stack lives in a `ViewModel` and survives rotation.

## Background playback

The sound is played by the core, not by Android. `PlaybackService` therefore does what a system player would:

- keeps the process alive as a foreground service, and holds the CPU and Wi-Fi locks while there is music;
- requests audio focus, pauses when another app takes it and resumes after short interruptions;
- pauses when headphones are disconnected;
- publishes a `MediaSession`, used by the notification, the lock screen and media buttons.

The position is only sent to the `MediaSession` again when it is more than 1.5 s away from what the system already works out by itself.

## Decisions

- **Covers go through the core.** It has those of downloads at hand without a network, checks addresses and redirects, and reaches HTTP servers on the local network, which Android blocks by default for Kotlin code.
- **The core changes as little as possible.** What is Harmonica's own lives outside `crates/`, so [updates](upstream.md) come in with few conflicts. The exceptions are listed there.
- **Only Spotify, Deezer, YouTube Music and Subsonic are offered.** The core carries other services, which join [one at a time](roadmap.md#more-services).
- **Deezer and YouTube Music sign in inside the app.** The core needs the cookies their pages set, which a browser does not hand over. `SignIn.kt` shows the page in a WebView with its host above it, passes the cookies on and then drops them, so nothing of the sign-in stays there.
- **The colors are the logo's, not the system's.** `Theme.kt` spells both schemes out. The splash screen and the window behind the first frame take theirs from `res/values*`, so a change there goes along.
- **YouTube's tokens come from a hidden page.** YouTube asks for a token before it hands out some streams, and only a real browser engine can make one. The core says when it needs one and what to run, and `Minter.kt` opens a page of YouTube in a WebView that is never on screen. It closes 20 seconds after the last token.
- **No account is on show for the core.** Its `showAccount` stops the music when it goes from one account straight to another, and here the switch only changes what is on screen. `Core.readSettings` is the one exception: the core tells the quality choices of the account on show alone, so it names each one in turn, always passing through none, which leaves the music playing.
