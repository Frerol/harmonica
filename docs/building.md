# Building

There are two stages: the Rust core, which produces a library and its Kotlin bindings, and then the Android app, which uses both. The steps below were carried out on Linux.

## Tools

| Tool | Version used | Notes |
| --- | --- | --- |
| Rust | the one in `rust-toolchain.toml` | `rustup` installs it by itself |
| cargo-ndk | latest | `cargo install cargo-ndk --locked` |
| JDK | 17 | |
| Android SDK | platform 37.2 | |
| Android NDK | 28.2.13676358 | Sonora's CI uses 27.2.12479018 |
| CMake | 4.4.5, from the Android SDK | builds the Opus codec and brings Ninja along |
| libclang | your distribution's | used by bindgen |

NDK 30 does not work: according to Sonora's CI, it refuses a target that bindgen names.

## Setup

The examples assume the SDK is in `~/Android/Sdk`.

```sh
git clone https://github.com/Frerol/harmonica
cd harmonica

rustup target add aarch64-linux-android
cargo install cargo-ndk --locked

~/Android/Sdk/cmdline-tools/latest/bin/sdkmanager \
  "platforms;android-37.2" "ndk;28.2.13676358" "cmake;4.4.5"

echo "sdk.dir=$HOME/Android/Sdk" > android/local.properties
```

Run `rustup target add` inside the repository, so the target goes to the toolchain the project pins.

## 1. Build the core

At the root of the repository:

```sh
export ANDROID_NDK_HOME=~/Android/Sdk/ndk/28.2.13676358
export PATH=~/Android/Sdk/cmake/4.4.5/bin:$PATH
scripts/mobile android target/mobile-android
```

The output has to be `target/mobile-android`, which is where Gradle looks. The first build takes several minutes. This stage only needs repeating when something in `crates/` changes, as after [an update from Sonora](upstream.md).

## 2. Build and install the app

```sh
cd android
export JAVA_HOME=/path/to/jdk-17
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`adb install -r` updates the app and keeps the sign-ins. Debug APKs built on different computers are signed differently, so moving between them means uninstalling, which deletes the app's data.

A debug build is called `app.harmonica.debug` and installs beside a release.

## Making a release

A release is signed with a key that stays out of the repository. Gradle reads where it is from `~/.config/harmonica/signing.properties`, or from the file that `HARMONICA_SIGNING` names:

```properties
storeFile=/path/to/release.jks
storePassword=…
keyAlias=harmonica
keyPassword=…
```

**Keep a copy of the key and its password somewhere safe.** Android only updates an app with one signed by the same key. If it is lost, everybody has to uninstall the app, and their data goes with it.

1. Raise `versionCode` and `versionName` in `android/app/build.gradle.kts`.
2. Build the core, then the app with `./gradlew :app:assembleRelease`.
3. Install the APK and try the sign-in and a song of each service.
4. Tag the commit as `v<version>`, push the tag and publish the APK on GitHub with its SHA-256. Mark an alpha as a pre-release.

Without the file, the release build comes out unsigned. The APK carries the licenses of the core and the icons under `assets/licenses`, and those of the Android libraries under `META-INF`.

## Common errors

| Message | Cause |
| --- | --- |
| ``is `cmake` not installed?`` | The SDK's CMake is not in `PATH` |
| `set ANDROID_NDK_HOME to the NDK folder` | `ANDROID_NDK_HOME` is not exported |
| `can't find crate for core` | The Android target is missing from the project's toolchain |
| `Unresolved reference 'sonora'` | The core was not built, or was written to another folder |
| `requires … to compile against version 37.1 or later` | SDK platform 37.2 is missing |

## Checks

The app has no automated tests yet. The core's run at the root, and need the ALSA headers on Linux:

```sh
cargo test --workspace
```
