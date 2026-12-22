# RadioDroid Desktop

A macOS-first desktop internet radio player built with Kotlin Multiplatform
and Compose Desktop, reusing the proven RadioDroid (GPL-3.0) station, metadata,
artwork, directory, reconnect and scrobbling logic. Windows remains the host
where the prototype was built and evidenced; Linux uses the same JVM/VLCJ code
path with platform packaging.

> This is a **separate desktop project** (`radiodroid-desktop/`). It does not
> modify `radiodroid-modern/` (Android) or the frozen top-level `app/` baseline,
> and it does not touch RadioVentana. Android/ADB are not used.

## What is in this prototype

- **Live Radio Browser directory** through the ported `DirectoryAccess` mirror
  circuit and request gate: Top clicked, Top voted, Trending and debounced
  search. Real directory data; no fake stations.
- **Real live audio** through VLCJ / libVLC 3.0.24. The Windows portable package
  and the macOS `.app`/`.dmg` bundle the libVLC runtime and plugins, so VLC does
  not have to be installed. **macOS build is provided through GitHub Actions CI;
  it was not built or run on the Windows authoring host.**
- **Real ICY/ID3 metadata** through a dedicated metadata reader feeding the
  ported RadioDroid normalizer and event tracker.
- **Bundled ScrobbleRadio connector catalogue (119 stations)**: exact stream
  URL or unambiguous homepage-host matching, the ported JSON-path, Spinitron,
  NPR Cadence/Composer, KEXP, Icecast/SHOUTcast, SecureNet WHSN and Melodía
  parsers, metadata cleaning and connector filter words. Records that are
  stale or need unproven audio identity are not published. The KEXP connector
  follows the station's official 5-play timeline synchronized with the
  buffered audio (no jumping titles), and the Melodía connector is bound to
  the three verified stable LETio CDN playlists.
- **Custom per-station metadata** (JSON/XML/TEXT, field mappings, refresh and
  freshness limits) through the ported `CustomMetadataParser`.
- **Suzuki Recognition (SRM_ONLY) is implemented**: the vendored SongRec
  fingerprint engine builds as a C-ABI `songrecfp.dll` (bundled as a resource,
  extracted read-only), a silent libVLC tap samples the decoded stream as
  mono PCM16, and Android's two-window confirmation publishes only
  twice-confirmed matches. It never substitutes stream or channel metadata,
  and it is off by default.
- **Favourites, history, artwork cache and settings** persisted locally.
- **Album artwork**: custom artwork hint, Last.fm / MusicBrainz search via the
  ported `TrackMetadataSearcher`, and station favicon fallback.
- **Lyrics (LRCLIB)**: the ported provider and strict matcher serve a lyrics
  sheet in the full player; only an exact artist+title match is accepted.
- **Last.fm and ListenBrainz** connection flows and scrobbling using the ported
  `LfmScrobblePolicy`, `LfmApiClient` and `ListenBrainzApiClient`.
- **Cross-platform credential vault**: Windows DPAPI (current user), macOS
  Keychain (single generic-password item through `/usr/bin/security`), Linux
  Secret Service (`secret-tool`), with an owner-only POSIX 600 file fallback
  whose description says it is unencrypted. Secrets are cached in memory so a
  session does not repeatedly ask the keychain.
- **Android <-> desktop migration**: Settings > *Imports & Stations*
  exports/imports a RadioDroid portable backup (`.rdbackup`, `backup.json`
  format `radiodroid-portable-backup` version 1) with favourites, settings,
  per-station metadata sources and track history; settings-only JSON import is
  accepted too. Passwords, session keys and tokens are never exported, and
  Android's `encryptedCredentials` section is never decrypted (reported as
  skipped).
- **RadioDroid Slop Edition UI, aligned with Android:** light Material 3 Expressive palette by default (dark toggle), top app bar with rounded logo and large title, pill search, category chips, station cards with favicons/flags/tags, navigation rail **in the Android drawer's order**, Android-style now-playing bar, always-on-top mini player, native menu bar and tray/menu-bar icon, Windows global media keys (`RegisterHotKey`).
- **Favorites folders, alarms, recordings and schedules:** nested folders with cycle-safe rules and per-station assignment; favorites Undo; radio alarms; progressive and **HLS recording** with `.cue.txt` track timelines, container sniffing and recorded-file playback; **−15 s rewind and an on-disk time shift window** ("Save part of the stream", pre-recording); the five Android recording settings with their exact labels; **OS-scheduled recordings** that fire through Windows Task Scheduler even when the app is closed (a headless capture process records the schedule and writes file, cue sheet and result); playlist import/Add station/Imported Stations/**Xtream Codes accounts**/**Radio Browser top categories**; Search; **Statistics** (the directory's support metrics) and the redacted in-app **log viewer** (Android's diagnostics).
- **Stream recovery** through the ported `ReconnectController` / `RetryPolicy`.

## Build and run

JDK 17 is needed for the desktop build.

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
HTTP server unless `LIVE_CAPTURE_SCROBBLE=0`). New optional checks:
`LIVE_SRM_CHECK=1` (SRM_ONLY must not use metadata), `LIVE_BACKUP_CHECK=0|1`
(portable backup round-trip); connector activity is reported in the periodic
`discovery=[...]` lines:

```powershell
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:liveCheck' '--console=plain'
```

### Windows portable package

```powershell
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:packagePortableZip' '--console=plain'
```

Output: `radiodroid-desktop/composeApp/build/compose/binaries/main/RadioDroid-1.0.0-windows-x64-portable.zip`.
Launch `RadioDroid.exe`; bundled libVLC is found in the adjacent `vlc/` folder
(`RADIODROID_VLC_DIR` overrides it).

### macOS `.app` / `.dmg` (built on macOS, preferably CI)

Install VLC 3.x (for example `brew install --cask vlc`) and run on macOS with
JDK 17:

```bash
export RADIODROID_VLC_MAC_DIR="/Applications/VLC.app/Contents/MacOS"
./gradlew :core:test :composeApp:jvmTest --console=plain
./gradlew :composeApp:createDistributable :composeApp:packageDmg --console=plain
```

`prepareBundledVlcMac` stages `lib/libvlc.dylib`, `lib/libvlccore.dylib` and
`plugins/` from VLC.app; `addBundledVlcToMacApp` copies them to
`RadioDroid.app/Contents/Resources/vlc`, and `packageDmg` depends on it. The
GitHub Actions workflow `.github/workflows/macos-ci.yml` runs the unit tests,
builds the SongRec fingerprint dylib (`cargo build --release --target
aarch64-apple-darwin`) so the recognition engine is present, builds the `.dmg`
for the **current** runners `macos-15` and `macos-26` (the retired `macos-13`
label is gone), verifies the bundled VLC and SRM files
and uploads the DMG + SHA-256. The workflow has **not been triggered from this
Windows workspace**, and the macOS runtime behaviour is **unverified on this
host**; signing/notarisation is required for distribution.

### Linux

The same `:composeApp` code uses `/usr/bin`/system libVLC (`libvlc.so`), the
Linux data directory and Secret Service (or owner-only file fallback). Build a
`.deb` with `TargetFormat.Deb` on Linux (`./gradlew :composeApp:packageDeb`).
Linux was not built or run on this host; the package metadata and runtime are
not verified.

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
`custom_metadata.json` and the artwork cache are plain local files. Last.fm
session keys and ListenBrainz tokens are **not** stored in settings:

- Windows: encrypted with DPAPI (current-user scope) in `credentials.dat`.
- macOS: one Keychain generic-password item (`net.programmierecke.radiodroid2.desktop.vault`)
  read/written with `/usr/bin/security`; a legacy owner-only file is migrated
  when found. macOS may show the normal Keychain access prompt once; the vault
  caches the item for the session. If the Keychain refuses, an owner-only POSIX
  600 file is used and the Settings description says so.
- Linux: Secret Service via `secret-tool` with the same single-item/cache
  behaviour and owner-only fallback.

Last.fm passwords are used only for the `auth.getMobileSession` request; they
are never persisted. ListenBrainz tokens are validated with `validate-token`
before being stored. No stream URL, API key, session key or token is written to
application logs.

## Documentation

- [docs/ANDROID_PARITY.md](docs/ANDROID_PARITY.md) — screen-by-screen Android
  parity matrix, side-by-side screenshot evidence, implemented features and
  remaining Android-only/missing features.
- [docs/REUSE_AND_ADAPTATION.md](docs/REUSE_AND_ADAPTATION.md) — exact port map,
  what was reused, what was adapted, and what is desktop-native.
- [docs/PLATFORM_FEASIBILITY.md](docs/PLATFORM_FEASIBILITY.md) — macOS, Windows
  and Linux build/runtime notes and gaps.
- [docs/SUZUKI_RECOGNITION.md](docs/SUZUKI_RECOGNITION.md) — the implemented
  SRM_ONLY recognition pipeline and its honest limits.
- [validation/RESULTS.md](validation/RESULTS.md) — commands, live evidence,
  unit tests, package hashes and honest limits.

## Licence and attribution

GPL-3.0. See [LICENCE](LICENCE). Ported sources retain an origin header naming
`radiodroid-modern` (`https://github.com/morckx/RadioDroid`) and this project
keeps the upstream RadioDroid attribution. The bundled ScrobbleRadio connector
catalogue (`core/src/main/resources/metadata_sources.json`) and parser
mappings come from `radiodroid-modern`, adapted from
[jbwharris/scrobblerad.io](https://github.com/jbwharris/scrobblerad.io)
(MIT, Copyright (c) 2025 James Harris). The bundled VLC runtime is distributed
under its own licence in `vlc/COPYING.txt` (Windows) or the staged VLC licence
copy (macOS).
