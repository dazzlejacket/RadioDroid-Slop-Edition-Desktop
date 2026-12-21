# RadioDroid Desktop

A Windows-first desktop internet radio player built with Kotlin Multiplatform
and Compose Desktop, reusing the proven RadioDroid (GPL-3.0) station, metadata,
artwork, directory, reconnect and scrobbling logic.

> This is a **separate desktop project** (`radiodroid-desktop/`). It does not
> modify `radiodroid-modern/` (Android) or the frozen top-level `app/` baseline,
> and it does not touch RadioVentana. Android/ADB are not used.

## What is in this prototype

- **Live Radio Browser directory** through the ported `DirectoryAccess` mirror
  circuit and request gate: Top clicked, Top voted, Trending and debounced
  search. Real directory data; no fake stations.
- **Real live audio** through VLCJ / libVLC 3.0.24. The portable package bundles
  the libVLC runtime and plugins, so VLC does not have to be installed.
- **Real ICY/ID3 metadata** through a dedicated metadata reader feeding the
  ported RadioDroid normalizer and event tracker. Station-name-only or generic
  titles are not invented into fake songs.
- **Custom per-station metadata** (JSON/XML/TEXT, field mappings, refresh and
  freshness limits) through the ported `CustomMetadataParser`.
- **Favourites, history, artwork cache and settings** persisted locally.
- **Album artwork**: custom artwork hint, Last.fm / MusicBrainz search via the
  ported `TrackMetadataSearcher`, and station favicon fallback.
- **Last.fm and ListenBrainz** connection flows and scrobbling using the ported
  `LfmScrobblePolicy`, `LfmApiClient` and `ListenBrainzApiClient`.
- **Material 3 Compose UI** for Browse, Favourites, History and Settings, with
  now-playing bar, playback controls, volume/mute, metadata editor and scrobble
  log.
- **Stream recovery** through the ported `ReconnectController` / `RetryPolicy`.

## Build and run

JDK 17 and the Android SDK are available in the workspace toolchain; only the
JDK is needed for the desktop build.

```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:run' '--console=plain'
```

Unit tests:

```powershell
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':core:test' ':composeApp:jvmTest' '--console=plain'
```

Headless live verification harness (real Radio Browser, real libVLC, real ICY
metadata, real policy; Last.fm/ListenBrainz API calls are captured by a local
HTTP server unless `LIVE_CAPTURE_SCROBBLE=0`):

```powershell
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:liveCheck' '--console=plain'
```

Build the Windows portable package (Compose app image + bundled libVLC):

```powershell
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:packagePortableZip' '--console=plain'
```

Output:

- App image: `radiodroid-desktop/composeApp/build/compose/binaries/main/app/RadioDroid/`
- Portable zip: `radiodroid-desktop/composeApp/build/compose/binaries/main/RadioDroid-1.0.0-windows-x64-portable.zip`

The portable app is launched by `RadioDroid.exe`. The bundled runtime is found
in the adjacent `vlc/` folder; set `RADIODROID_VLC_DIR` to override it.

## Last.fm API key

Last.fm application API key/secret are read at build time from the untracked
`radiodroid-desktop/local.properties`:

```properties
lastfm.api.key=...
lastfm.api.secret=...
```

They are copied into a generated build resource (`radiodroid-build.properties`)
and can also be supplied at runtime with `LASTFM_API_KEY` /
`LASTFM_API_SECRET` or system properties. **Never commit `local.properties` or
real keys/secrets.** The prototype build in this workspace has a key configured
locally; only the user's own Last.fm account can be signed in through the UI.

## Data and credentials

Application data is stored in:

- Windows: `%APPDATA%\RadioDroidDesktop`
- macOS: `~/Library/Application Support/RadioDroidDesktop`
- Linux: `$XDG_CONFIG_HOME/radiodroid-desktop` or `~/.config/radiodroid-desktop`

`settings.json`, `favorites.json`, `history.json`, `scrobbles.json`,
`metadata-configs.json` and the artwork cache are plain local files.
Last.fm session keys and ListenBrainz tokens are **not** stored in settings:

- Windows: encrypted with DPAPI (current-user scope) in `credentials.dat`.
- Other platforms: currently an owner-only (POSIX 600) file, **not encrypted**;
  a native keyring is a documented follow-up.

Last.fm passwords are used only for the `auth.getMobileSession` request; they
are never persisted. ListenBrainz tokens are validated with `validate-token`
before being stored. No stream URL, API key, session key or token is written to
application logs.

## Documentation

- [docs/REUSE_AND_ADAPTATION.md](docs/REUSE_AND_ADAPTATION.md) — exact port map,
  what was reused, what was adapted, and what is desktop-native.
- [docs/PLATFORM_FEASIBILITY.md](docs/PLATFORM_FEASIBILITY.md) — macOS and Linux
  viability, platform-specific gaps and packaging notes.
- [docs/SUZUKI_RECOGNITION.md](docs/SUZUKI_RECOGNITION.md) — separate portable
  song-recognition investigation (not wired into playback).
- [validation/RESULTS.md](validation/RESULTS.md) — commands, live evidence,
  unit tests and honest limits.

## Licence and attribution

GPL-3.0. See [LICENCE](LICENCE). Ported sources retain an origin header naming
`radiodroid-modern` (`https://github.com/morckx/RadioDroid`) and this project
keeps the upstream RadioDroid attribution. The bundled VLC runtime is
distributed under its own licence in `vlc/COPYING.txt`.
