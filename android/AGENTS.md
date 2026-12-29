# Harmonica for Android

The Kotlin app over the Rust core in `../crates`. The root `AGENTS.md` comes from sonora-core and
covers the core. Read `../docs/arquitetura.md` before changing how the parts talk to each other.

- **Leave `crates/` alone.** What is Harmonica's lives in `android/` and `docs/`, so merges from
  upstream stay clean.
- **Only `Core.kt` calls the core.** Screens and the service watch its flows. Callbacks from the core
  arrive on its own threads.
- **Do not rename `NativeHost` or its package.** The core exports a JNI function under that name.
- **Do not call `showAccount`.** It stops the music when the account on show changes.
- **Covers load through `Covers`**, which reads them through the core.
- **Never log addresses, tokens or credentials.** Cover addresses of a Subsonic server are signed.
- Code and commits are in English, the interface and `docs/` in Portuguese.

Build the core with `scripts/mobile android target/mobile-android` at the root, then run
`./gradlew :app:assembleDebug` here. `../docs/compilar.md` has the versions and the environment.
Keep the documentation in step with what the app does.
