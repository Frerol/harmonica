# Contributing

The project is young and changes quickly. The [roadmap](docs/roadmap.md) lists what is missing. Before starting on something large, open an issue to agree on the direction.

## Reporting a problem

Open an [issue](https://github.com/Frerol/harmonica/issues) with:

- what you did, what you expected and what happened;
- the version of Harmonica, at the end of **Ajustes** (Settings);
- the device and its Android version;
- the service involved and, for Subsonic, which server and version;
- the relevant part of the [logs](docs/usage.md#reading-the-logs).

**Remove addresses, usernames, passwords and tokens before publishing.** Do not take Harmonica's problems to Sonora's channels unless they also happen in Sonora's own apps.

## Proposing a change

1. [Build](docs/building.md) the project and read the [architecture](docs/architecture.md).
2. Leave `crates/` alone. Changes there make it harder to [follow Sonora](docs/upstream.md) and usually belong in the original project.
3. Test on a device, and say in the pull request what you tested.
4. Update the documentation the change affects.

The conventions for code, language and commits are in [`AGENTS.md`](AGENTS.md).

By contributing, you agree to release your contribution under the GPL-3.0 or later.
