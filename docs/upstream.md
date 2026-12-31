# Following Sonora

Harmonica starts from [sonora-core](https://github.com/sonorahq/sonora-core) and keeps its whole history. The services change often, and fixes tend to appear there first.

## Bringing in updates

Once, in a new clone:

```sh
git remote add upstream https://github.com/sonorahq/sonora-core
```

For each update, from the `harmonica` branch:

```sh
git fetch upstream
git log --oneline harmonica..upstream/main
git merge upstream/main
```

After the merge, [build](building.md) the core and the app again, in that order. If the core's API changed, the Kotlin code stops compiling and the errors show where to adjust, almost always in `Core.kt`.

Before pushing, test the sign-in, the search and one song of each service on a device.

## Conflicts

Outside `android/` and `docs/`, Harmonica changes these of Sonora's files:

- **`README.md`** is entirely ours. Keep our version:

  ```sh
  git checkout --ours README.md
  git add README.md
  ```

- **`AGENTS.md`** has our guidelines first and Sonora's below them, under "The core (inherited from sonora-core)". Keep our part and take their changes to the rest.
- **`crates/music/src/vault.rs`** and **`crates/mobile/src/downloads.rs`** can keep downloads on an SD card, which the core had no way to do. Keep `Vault::set_card`, `Place::Card` and `set_download_card` with what uses them.
- **`crates/mobile/src/library.rs`** has `pinned_playlists`, which hands the pins of Spotify to the app.
- **Custom headers for Subsonic**, which the core had no way to send. Keep `crates/music/src/headers.rs` and what uses it: `SignIn::Credentials` in `crates/music/src/lib.rs` (matched in `crates/jellyfin` too), `follow` in `crates/music/src/picture.rs`, `media_with` in `crates/sound/src/ranged.rs`, `with_headers` in `crates/subsonic` and `ServerHeader` in `crates/mobile/src/session.rs`. The clients these build start from `tls::builder()`, never from reqwest's own, or Clippy refuses them.
- **Smart shuffle on the phone**, whose rules the core had but did not hand out. Keep `SmartShuffle` and `smart_shuffle` in `crates/mobile/src/player.rs`, `player/foresight.rs`, `keeper.rs` and `lib.rs`.
- **Lists of several accounts**, which the core could queue but not start. Keep `play_mixed`, `SongKey` and `PlayMixed` in `crates/mobile/src/lib.rs`, `models.rs`, `player.rs` and `player/foresight.rs`, with `source_uids` and `drop_entries` in `crates/logic/src/queue.rs`, which tell the songs of each account apart and take them out when it signs out. `drop_entries` has to clear every list of `Order`, so look at it when the queue gets a new one.
- **A search in each account at a time** instead of one in all of them. Keep `searching` in `crates/mobile/src/lib.rs` as a map by account.

Beyond that, leave `crates/` alone. A fix that would help Sonora too should be proposed to the original project.

## What to watch for

- `rust-toolchain.toml`: a new Rust version means installing the Android target again.
- `crates/mobile/src/android.rs`: the name of the `attach` function has to match `NativeHost.kt`.
- `.github/actions/ndk/action.yml`: shows the NDK Sonora builds with.
- The workflows in `.github/workflows` are Sonora's. They run by themselves only on the `main` branch or on pull requests.
