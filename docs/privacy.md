# Privacy

Harmonica has no server of its own, no ads and no telemetry. It talks to the services you sign in to and to the image servers their covers come from.

## What leaves the device

- **Spotify:** the sign-in, searches, requests for music and changes you make, such as likes. What you listen to is also reported to the service, as with any ordinary player.
- **Subsonic:** the same, only to the server you set up. With an `http://` address, the data travels unencrypted. Outside your own network, use `https://` or a VPN.

## What stays on the device

| Data | Where |
| --- | --- |
| Sign-ins | `files/sonora/accounts` |
| Queue and state | `files` |
| Library, covers and played songs | `cache` |
| Logs | `cache/core.log` and the ones before it |

These folders are private to the app, and Android keeps other apps from reading them. Within them, however, **the Subsonic sign-in, password included, is stored without any encryption of its own**. Someone with root access, or with USB debugging authorized and a debug APK installed, can read it. Prefer a password you use only for that server.

The app turns off Android's backup, so that sign-ins are not copied to the cloud.

**Sair** (Sign out) in **Ajustes** (Settings) deletes that service's sign-in. To delete everything, clear the app's data in Android's settings or uninstall it.

## Permissions

| Permission | Purpose |
| --- | --- |
| `INTERNET` | Talking to the services |
| `ACCESS_NETWORK_STATE` | Knowing whether there is a network and whether it is metered |
| `ACCESS_LOCAL_NETWORK` | Reaching a server at home on Android 17 and later |
| `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Playing while the app is off screen |
| `WAKE_LOCK` | Keeping the device awake during playback |

Only local network access is asked for, and only when signing in to Subsonic. You can refuse it if your server is on the internet.
