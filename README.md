<div align="center">
  <h1>RadioDroid — Slop Edition (Desktop)</h1>
  <p><strong>A cross-platform desktop internet radio player (Windows / macOS / Linux) built with Kotlin Multiplatform, Compose Desktop, and libVLC, reusing the proven RadioDroid Slop Edition core.</strong></p>
  <p>
    <a href="LICENCE"><img src="https://www.gnu.org/graphics/gplv3-with-text-84x42.png" alt="GPL-3.0 License" /></a>
  </p>
  <p>
    <strong>Android companion app:</strong>
    <a href="https://github.com/dazzlejacket/RadioDroid-Slop-Edition">RadioDroid-Slop-Edition</a>
  </p>
</div>

---

## Disclaimer (Why "Slop Edition"?)

This is a **heavily AI-assisted desktop companion** to **[RadioDroid — Slop Edition (Android)](https://github.com/dazzlejacket/RadioDroid-Slop-Edition)**, reusing the ported RadioDroid (GPL-3.0) station, metadata, artwork, directory, reconnect, archive, auto-folder, backup, and scrobbling logic.

- **Free, open-source (GPL-3.0), and non-commercial.**
- **100% local / on-device** — no proxy server, no telemetry, no bundled personal API keys.
- Provided as-is with zero warranty.

---

## Screenshots

| Stations (Light) | Favorites | Radio Archives |
|---|---|---|
| ![Stations](validation/fresh-desktop/desktop-new-stations.png) | ![Favorites](validation/fresh-desktop/desktop-new-favorites.png) | ![Archives Hub](validation/archives-screens/desktop-archives-hub.png) |

| Archives Playing | Recordings & Timelines | Settings |
|---|---|---|
| ![Archives Playing](validation/archives-screens/desktop-archives-browse-playing.png) | ![Recordings](validation/fresh-desktop/desktop-new-recordings.png) | ![Settings](validation/fresh-desktop/desktop-new-settings.png) |

---

## Features

- **Live Radio Browser directory** — Top clicked, Top voted, Trending, and debounced search with mirror failover.
- **Real live audio (bundled libVLC)** — Windows portable zip and macOS `.app`/`.dmg` bundle the libVLC runtime and plugins so VLC does not need to be installed separately.
- **Radio Archives** — browse and play archived shows from **WFMU**, **KEXP**, and the **Internet Archive** with real song start-time playlists.
- **Recognition Mode** — opt-in audio fingerprinting (`songrecfp` C-ABI engine, two-window confirmation) for streams and archive audio without track tags.
- **On-device metadata discovery (119 bundled connectors)** — Spinitron, NPR Cadence/Composer, KEXP (5-play buffer-synchronized timeline), KCRW, CHIRP, BBC, SomaFM, Melodía (stable LETio CDN playlists), Icecast/SHOUTcast/AzuraCast, plus custom per-station JSON/XML/TEXT endpoints and ICY/ID3 stream metadata.
- **Album artwork & LRCLIB lyrics** — verified artwork from custom hints, Last.fm/MusicBrainz, and station favicon fallback, plus strict-matched LRCLIB lyrics.
- **Last.fm & ListenBrainz scrobbling** — ported scrobble policy with threshold and duplicate protection, stored securely in the OS credential vault (Windows DPAPI, macOS Keychain, Linux Secret Service).
- **Favorites, Auto-Folders & Imports** — nested folders, Undo, **Create from...** (Genre / Location / Language), M3U file/URL import, Xtream Codes accounts, and Radio Browser top categories.
- **Recordings, Time-shift & OS-Scheduled Recordings** — progressive and **HLS recording** with `.cue.txt` timelines, −15 s rewind / on-disk time-shift / pre-recording, and Windows Task Scheduler integration that fires headlessly even when the app is closed.
- **Android ↔ Desktop Portable Backup (`.rdbackup`)** — migrate favorites, folders, settings, custom metadata bindings, and history between Desktop and **[RadioDroid Android](https://github.com/dazzlejacket/RadioDroid-Slop-Edition)**.
- **Slop Edition Material 3 Expressive UI** — light and dark themes, always-on-top mini player, system tray/menu-bar icon, Windows global media keys, Statistics, and redacted Diagnostics log.

---

## Installation

Download packages from [GitHub Releases](https://github.com/dazzlejacket/RadioDroid-Slop-Edition-Desktop/releases) and verify checksums against `SHA256SUMS.txt`:

### Windows (x64) — Verified
1. Download `RadioDroid-1.0.0-windows-x64-portable.zip`.
2. Extract to any folder (e.g. `C:\Apps\RadioDroid\`).
3. Run `RadioDroid.exe` (libVLC is bundled in the adjacent `vlc/` directory).

### macOS (Apple Silicon / Intel) — Built & Verified via GitHub Actions CI
1. Download `RadioDroid-1.0.0-macos-arm64.dmg` (Apple Silicon) or `RadioDroid-1.0.0-macos-x64.dmg` (Intel, if available for the release).
2. Open the `.dmg` and drag **RadioDroid.app** to `/Applications`.
3. **Unsigned app note:** The macOS `.dmg` is not Apple Developer ID signed or notarized. On first launch, right-click `RadioDroid.app` → **Open** (or run `xattr -cr /Applications/RadioDroid.app`).
4. *Runtime note: macOS packages are built and verified in GitHub Actions CI, but have not been interactively run on physical macOS hardware by the author.*

### Linux — Build from Source (Unverified Runtime)
Linux uses the same JVM/VLCJ codebase with system `libvlc` (`libvlc.so`). Linux packages and runtime have **not** been built or verified on this Windows host. To build locally with JDK 17 and `libvlc` installed:

```bash
./gradlew :core:test :composeApp:jvmTest -PexcludeLocalSecrets=true
./gradlew :composeApp:packageDeb -PexcludeLocalSecrets=true
```

---

## Building Locally

Requires **JDK 17**.

```powershell
# Run unit tests (JUnit 5, with 30 s per-test and 5 min task watchdogs)
.\gradlew.bat :core:test :composeApp:jvmTest -PexcludeLocalSecrets=true --console=plain

# Run desktop app
.\gradlew.bat :composeApp:run --console=plain

# Build Windows portable zip (requires VLC 3.x installed at C:\Program Files\VideoLAN\VLC)
.\gradlew.bat :composeApp:packagePortableZip -PexcludeLocalSecrets=true --console=plain
```

To supply optional Last.fm app credentials locally without committing secrets, add `lastfm.api.key` and `lastfm.api.secret` to git-ignored `local.properties` or set `LASTFM_API_KEY` / `LASTFM_API_SECRET` at runtime. Public release builds pass `-PexcludeLocalSecrets=true` so machine-local credentials are never bundled.

---

## Data & Credentials

- **Windows:** `%APPDATA%\RadioDroidDesktop` (credentials encrypted with DPAPI in `credentials.dat`)
- **macOS:** `~/Library/Application Support/RadioDroidDesktop` (macOS Keychain)
- **Linux:** `$XDG_CONFIG_HOME/radiodroid-desktop` or `~/.config/radiodroid-desktop` (Secret Service via `secret-tool`, or POSIX 600 fallback)

Last.fm passwords are never stored. No stream URL, API key, session key, or token is written to logs.

---

## Known Limitations

- **macOS:** Built and bundle-verified in GitHub Actions CI, but **not Apple-notarized** and **not runtime-tested on physical Mac hardware**. OS-scheduled recordings (`launchd`) are not yet wired on macOS (Windows Task Scheduler is implemented and verified).
- **Linux:** Source-compatible JVM/VLCJ path, but **not built or runtime-tested** for this release; `systemd` scheduled recordings are not yet wired.
- **Recognition Mode:** Depends on the external Shazam recognition endpoint; no offline song matching is claimed.
- **Last.fm / ListenBrainz:** Verified against mock servers; real third-party accounts were not contacted during release QA.
- **Android-only features not ported:** Android Auto, Google Cast, home screen widget, WebDAV backup, and xmplaylist/StellarTunerLog. See [docs/ANDROID_PARITY.md](docs/ANDROID_PARITY.md).

---

## Related Repository

- **Android App:** [dazzlejacket/RadioDroid-Slop-Edition](https://github.com/dazzlejacket/RadioDroid-Slop-Edition)

---

## License & Attribution

Licensed under **GPL-3.0**. See [LICENCE](LICENCE).
- Ported Java core retains origin headers naming `radiodroid-modern` ([morckx/RadioDroid](https://github.com/morckx/RadioDroid)) and upstream [segler-alex/RadioDroid](https://github.com/segler-alex/RadioDroid) (GPL-3.0).
- Bundled ScrobbleRadio connector catalogue and parsers adapted from [jbwharris/scrobblerad.io](https://github.com/jbwharris/scrobblerad.io) (MIT, Copyright © 2025 James Harris).
- Recognition fingerprint engine adapted from [SongRec](https://github.com/marin-m/SongRec) (GPL-3.0+).
- Bundled libVLC runtime is distributed under its own license (`vlc/COPYING.txt`).
