# Changelog
All notable changes to RadioDroid — Slop Edition (Desktop) are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

## [1.0.0-slop] - 2026-12-23

### Added
- **Cross-platform Compose Desktop player**: Radio Browser directory, live libVLC audio playback (bundled on Windows & macOS), ICY/ID3 metadata, 119 bundled ScrobbleRadio connectors, custom per-station metadata, verified album artwork, and LRCLIB lyrics.
- **Radio Archives**: browse and play archived shows from WFMU, KEXP, and the Internet Archive with real song start-time playlists.
- **Recognition Mode**: opt-in audio fingerprinting (`songrecfp` C-ABI engine, two-window confirmation) for streams and archive audio without track tags.
- **Favorites & Auto-Folders**: nested folders, Undo, and **Create from...** (Genre / Location / Language) sharing the same planner logic as Android.
- **Recordings, Time-shift & OS-Scheduled Recordings**: progressive & HLS recording with `.cue.txt` timelines, −15 s rewind / time-shift / pre-recording, and Windows Task Scheduler headless capture.
- **Imports & Portable Backup**: M3U file/URL import, Xtream Codes accounts, Radio Browser top categories, and `.rdbackup` interchange with RadioDroid Android.
- **Scrobbling & Credential Vault**: Last.fm and ListenBrainz scrobbling with Windows DPAPI / macOS Keychain / Linux Secret Service credential storage.
- **Test timeout watchdogs & macOS CI**: 30 s per-test JUnit 5 timeouts (`SEPARATE_THREAD`), 5-minute Gradle test task timeouts, and GitHub Actions macOS `.dmg` builds (Apple Silicon + Intel).

### Fixed
- Fixed unbounded `while (true)` mock HTTP stream loop in `RecordingPipelineTest` and added active stream cleanup in `TimeshiftSpoolTest` to eliminate test worker hang risk.
- Fixed Groovy `File(stage, "lib")` typo in `composeApp/build.gradle` `prepareBundledVlcMac` task that would fail on macOS.
- Fixed `generateBuildConfigResources` appending duplicate keys on incremental builds and added `-PexcludeLocalSecrets=true` so public release builds never bundle machine-local `local.properties` credentials.
