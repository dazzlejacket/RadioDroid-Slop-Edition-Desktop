# Android parity: RadioDroid Slop Edition vs RadioDroid Desktop

**Date:** 2026-12-22 (updated; first published 2026-12-21)
**Android reference:** running `net.programmierecke.radiodroid2` v0.86.913-morckx on the connected Moto G Power 5G (1080×2400, usually in landscape while docked). Screenshots: `validation/android-*.png` (2026-12-21) and the fresh captures of 2026-12-22 in `validation/fresh-android/android-fresh-*.png` (stations, favorites, history, alarm, drawer, full player, settings root and the Playback/Metadata/Recording & Rewind/Advanced screens, Statistics, Log, and the device-equalizer entry).
**Desktop reference:** `radiodroid-desktop/` built on Windows 11 (packaged portable zip, 2560×1640 physical at 200 % display scale).
**Scope rule:** re-use the ported Android logic in `:core`; Android-only platform integrations are adapted honestly or documented, never faked with disabled controls.

## Screens compared while running

| Screen | Android running screenshot | Windows running screenshot | Side-by-side |
|---|---|---|---|
| Stations (Top Click) | `android-stations-topclick.png`, `fresh-android/android-fresh-stations.png` | `desktop-parity-stations.png` | `parity-stations.png` |
| Favorites | `android-favorites.png`, `fresh-android/android-fresh-favorites.png` | `desktop-parity-favorites.png` | `parity-favorites.png` |
| History | `android-main.png`, `fresh-android/android-fresh-history.png` | `desktop-parity-history.png` | `parity-history.png` |
| Full player | `fresh-android/android-fresh-player.png` | desktop now-playing dialog | — |
| Settings (root) | `android-settings.png`, `fresh-android/android-fresh-settings.png` | `desktop-parity-settings.png` | `parity-settings.png` |
| Settings: Playback | `fresh-android/android-fresh-settings-playback.png` | desktop Settings > Playback | — |
| Settings: Metadata (lyrics entries) | `fresh-android/android-fresh-settings-metadata.png` | desktop Settings > Metadata | — |
| Settings: Recording & Rewind | `fresh-android/android-fresh-settings-recording.png`, `android-settings-recording.png` | desktop Settings > Recording & Rewind | — |
| Settings: Advanced | `fresh-android/android-fresh-settings-advanced.png`, `android-settings-advanced.png` | desktop Settings > Advanced | — |
| Statistics | `fresh-android/android-fresh-statistics.png` | desktop Statistics screen | — |
| Log | `fresh-android/android-fresh-log.png` | desktop Log screen | — |
| Drawer | `android-drawer.png`, `fresh-android/android-fresh-drawer.png` | desktop navigation rail in every Windows screenshot | — |
| Desktop-only parity screens | — | `desktop-parity-alarm.png`, `desktop-parity-folders.png`, `desktop-parity-recordings.png`, `desktop-parity-scheduled.png`, `desktop-parity-import.png`, `desktop-parity-imported.png`, `desktop-parity-addstation.png`, `desktop-parity-search.png` | — |

The 2026-12-22 Android captures were taken from the running app on the connected phone with navigation only (no settings, data or installs were changed; the phone was returned to its home screen). The on-device equalizer activity could not be opened on that phone: tapping the entry stays on the Playback screen (the platform audio effect is not offered there), so the desktop's equalizer is verified against the ported storage rules and the libVLC bands, not against a device screenshot of that screen.

`scripts/capture-window.ps1` (PrintWindow) and `scripts/compare-screens.py` (side-by-side composites, dominant palette with shares, palette match share, row-brightness profile correlation) are the tooling for the visual comparison; the palette and structure numbers of each pair are printed by the script.

## Visual identity

Aligned with `radiodroid-modern/app/src/main/res/values/colors.xml` and its Material 3 Expressive styles:

- **Light scheme is the default** (dark toggle retained): background `#F8F7FC`, primary `#125688`, secondary-container `#D3E4FF` selection pills, white player surface, `#ECEAF4` thumbnail/tag surface, `#5F606B` secondary text; dark scheme uses Android's `#121318`, `#1A1C22`, `#5AAAE0`.
- Top bar with rounded app icon tile and large bold screen title, pill search field, category chips with tonal selection, rounded 14dp artwork tiles, bold 16sp card titles, 13sp secondary line with country flag + bitrate + location/language, 12sp tags line, rounded tonal Play buttons, circular primary-container play button in the now-playing bar.
- Desktop adaptation: the Android navigation drawer becomes a persistent desktop navigation rail **in the Android drawer's order** (Favorites first, Stations, History, Alarm, Scheduled recordings, Add station, Import, Imported Stations, Recordings, Folders, Search, divider, Settings last) — the order was wrong in the first parity pass and is fixed now; the Android mini-player becomes a bottom now-playing bar plus always-on-top mini-player window. **Near me** is the one drawer item the desktop cannot offer (it needs the device location) and is documented as such, not faked.

## Feature matrix

Legend: **Yes** implemented and tested; **Adapted** desktop equivalent; **No** not ported (documented below, no fake control).

| Android area / feature | Desktop status | Notes |
|---|---|---|
| Stations directory: Local, Top Click, Top Vote, Changed Lately, Trending, Search | **Yes** | Live Radio Browser mirrors via ported `DirectoryAccess`; Local = favorites + imported, sorted by name. |
| Station artwork / favicons | **Yes** | Downloaded into artwork cache, shown in Station and now-playing artwork; fallback radio icon. |
| Country flags, bitrate, location/language, tags | **Yes** | Flag emoji from country code; state/country/language; format details expandable. |
| Play / pause / stop / reconnect, volume, mute | **Yes** | VLCJ/libVLC, ported `ReconnectController`. |
| Metadata: Automatic ICY/ID3, Custom JSON/XML/TEXT endpoint | **Yes** | Ported normalizer, tracker, custom parser and freshness; per-station editor. |
| ScrobbleRadio 119-station catalogue and filtering | **Yes** | Ported registry + parsers (JSON-path, Spinitron, NPR, KEXP, Icecast/SHOUTcast, WHSN, Melodía, AzuraCast/Infomaniak), exact stream/homepage match, stale/audio-identity rejection. |
| **KEXP** | **Yes (buffer-synchronized)** | The bundled connector now polls the station's official `api.kexp.org/v2/plays/?limit=5&format=json` through the ported `KexpPlayTimeline`/`KexpPlaySynchronizer`: the play active at the listener's buffered playhead is selected (15 s transport latency), titles never jump ahead of the audio, buffer jitter never regresses backwards, airbreaks clear the track without a failure backoff, long tracks keep a 12-minute lease, and KEXP's direct archive.org artwork is used instead of the 307-redirect coverartarchive URL. Verified live on the KEXP 128 k MP3 stream (`validation/livecheck-kexp.txt`): every emitted title advanced monotonically, no repeated regression. |
| **Melodía (melodiastereo.com / LETio `gs=7000`)** | **Yes (stable streams, verified)** | The three stable CDN playlists `master.letio.com/io/?gs=7000&idCDN={90,60,50}&try=0&type=segments.m3u8` (no Referer/Origin/cookies needed) are in the bundled registry beside the legacy endpoints and the `melodiastereo.com` homepage match. Playback verified for 20 minutes continuous (`validation/livecheck-melodia-extended.txt`) plus the 75 s recording run (`validation/livecheck-melodia-hls.txt`). The station's `api.instant.audio` record runs ahead of the audio, so the freshness rule refuses it as a now-playing title — as on Android; no track titles are invented. |
| Favorites add/remove + Undo | **Yes** | Undo button on Favorites after removal. |
| Favorite folders (nested, create/rename/delete, cycle-safe move, station assignment) | **Yes (Adapted)** | Ported `FolderManager` rules into desktop core; Favorites chips, folder button per station, Folders screen. No Android multi-select grid on Folders screen. |
| History (stations + per-station track expansion, clear) | **Yes** | Grouped by station; expand shows tracks with album/source/rule/time. |
| Track metadata overrides per station | **Yes** | CUSTOM endpoint editor; Automatic/CUSTOM/**SRM_ONLY (Suzuki Recognition, see below)**. |
| **Suzuki Recognition (SRM_ONLY)** | **Yes (Windows-verified engine; live network match not guaranteed in a short run)** | The real SongRec pipeline: the vendored GPL-3.0+ fingerprint crate builds as `songrecfp.dll` (223,744 bytes, SHA-256 `C81A4B16…`, bundled as a core resource, extracted read-only before loading) and now exposes a plain C ABI; a second, silent libVLC media player converts the decoded stream to mono 16 kHz PCM16 and feeds a 12-second window tap; `SrmProvider` sends the fingerprint to the Shazam catalogue with RadioDroid's exact request/validation, `SrmConfirmation` requires two non-overlapping windows (≥8 s apart, offsets advancing with the elapsed time) before anything is published, and a twice-confirmed match flows through the one metadata pipeline with source SRM and feeds history/scrobbles like a stream title. The engine is unit-tested on this host (a synthetic window fingerprints deterministically); the editor offers SRM_ONLY exactly when the engine is available. A live on-air confirmation is not guaranteed within a short window and was not observed in the SRM live run — that is stated, not papered over. |
| Album artwork | **Yes** | Custom artwork hint, Last.fm search when key present, MusicBrainz Cover Art fallback, station favicon. |
| Last.fm + ListenBrainz auth and scrobbling | **Yes (protocol-tested)** | Ported policy/clients; auth via OS vault; live tests use local capture server, no real user account verified. |
| Sleep timer | **Yes (Desktop-adapted)** | 15/30/60 min/Off in Settings > Playback. |
| Radio alarm | **Yes (Desktop-adapted)** | Alarm screen CRUD, daily/weekly/one-time; runs while the desktop app is open (Android uses AlarmManager). |
| Stream recording (progressive) | **Yes** | Second HTTP stream capture, container sniffing (MP3/AAC/OGG/FLAC), RadioDroid naming, play/delete; live-verified with real bytes and playback through libVLC. |
| **HLS recording** | **Yes (live-verified)** | `HlsStreamRecorder` resolves the master playlist to the best variant, sniffs MPEG-TS / fMP4 (`#EXT-X-MAP` init) / ADTS from the first segment, follows the live media playlist at its target duration without ever re-downloading a segment, downloads an ended playlist completely, refuses encrypted playlists, and writes one playable file. Verified on the real Melodía CDN: 199,656-byte `.ts` file recorded and played back through libVLC (`validation/livecheck-melodia-hls.txt`). A scheduled HLS capture gets its cue timeline from the station's ScrobbleRadio connector polled at most once a minute. |
| Recording timeline / cue sheets | **Yes** | Ported `RecordingTimeline`, `CueSheetReader`, `RecordingFileNaming`; writes `.cue.txt`, shows timeline entries, live recording/playback verified. |
| **Recording name format / pre recording** | **Yes** | Settings > Recording & Rewind carries Android's five entries with their exact labels: Name format (the four stored `${...}` templates), Pre recording (seconds from the time shift written in front of the file), Enable rewind, Rewind button in mini player, Time shift buffer. |
| **Rewind / time-shift** | **Yes (Desktop-adapted, live-verified)** | One rolling on-disk spool (two alternating files capped at the window, every byte indexed by `AudioFrameTiming`) serves Android's three mechanisms: the **−15 s rewind toggle** (tap behind live = back to live, snapshot runs out → auto return, metadata suppressed while behind live — verified live), **"Save part of the stream"** (5/10/15 min or everything, frame-aligned, Android's clip naming), and the **pre-recording** bytes in front of a recording. The window follows the Time shift buffer setting (1–30 min; one minute is kept when only rewind is on). |
| Scheduled recordings | **Yes (OS-scheduled)** | **Scheduled recordings survive app closure**: every saved schedule is registered with Windows Task Scheduler (`RadioDroidDesktop-Recording-<uid>`) firing the packaged executable with `--headless-record`; the headless process applies Android's `ScheduleStartPolicy` grace (more than 10 minutes late → `SKIPPED_TOO_LATE`), waits the exact padding, records duration + paddings, writes file, cue sheet, recording entry and schedule result, and exits. A development run has no single executable to register and says so. macOS launchd / Linux systemd timers follow the same contract but are not wired on this build. |
| Import M3U/M3U8, PLS, OPML, Radio Browser JSON from file or URL | **Yes** | Ported parsers, duplicate-free merge into Imported Stations; live local-playlist URL test passed. |
| **Xtream Codes import** | **Yes (mock-verified)** | Ported `XtreamCredentials` address normalisation, `XtreamClient` (auth `auth==1`+Active, live catalogue with category labels, `direct_source` preference, container/format fallback), `XtreamOutputFormat`; the channels land in Imported Stations under Imported Playlists > server > category, a re-import refreshes in place, and the account is never stored. Verified against a local mock account (`validation/livecheck-xtream` in the combined log) — a real provider account is the user's to supply. |
| **Top categories import** | **Yes (live-verified)** | The four Radio Browser lists (Top Vote, Changed Lately, Top Click, Currently Heard) as one import with one sub-folder per list. |
| Add station manually | **Yes** | Name + stream URL + optional homepage; persisted in Imported Stations; HLS URLs are detected (a live run caught and fixed that). |
| Imported Stations screen | **Yes** | Play/favorite/metadata/remove; also included in Local. |
| Backup/restore `.rdbackup` and settings-only JSON | **Yes** | Android-compatible schema; favourites, imported stations, folders + assignments, metadata configs, settings, history, recording schedules and desktop alarms extension. Credentials never exported/decrypted. |
| **Equalizer** | **Yes (Adapted)** | Android's storage rules verbatim (`EqualizerBandLevels`, millibel CSV, fit-to-bands, percent conversion — unit-tested) on libVLC's ten fixed bands (31.25 Hz–16 kHz) with pre-amplification, off by default as on Android; no presets, exactly like the Android screen. Live-verified: playback continued after applying gains. The phone's own equalizer screen could not be opened for a screenshot (the platform effect is not offered on that device). |
| **Lyrics (LRCLIB)** | **Yes** | Ported `LrclibProvider`/`LyricsMatcher`/`LyricsRepository`: exact artist+title acceptance only, search scoring, LRC time codes stripped when only synced lyrics exist, bounded cache. The full player offers "Show the lyrics of the current track" when a track is known; the sheet carries Android's states (Looking up the lyrics… / found / instrumental / No lyrics were found for this track); Settings > Metadata carries "Look up the lyrics of the current track" and the LRCLIB source line. Unit-tested against a local LRCLIB mock. |
| **Statistics** | **Yes** | Android's Statistics screen is the Radio Browser directory's own support metrics (`json/stats`); the desktop shows the same name/value rows with the mirror in use. Captured on the device (`fresh-android/android-fresh-statistics.png`) and implemented as a screen reachable from Settings > Advanced, like on Android. |
| **Diagnostics (in-app log)** | **Yes** | Ported `LogRedactor` (URL credentials, secret-named parameters, tokens, e-mails, private IPs — every rule unit-tested) and a bounded 2000-line ring buffer with the Off/Normal/Verbose/All levels; DIAG summary lines (sorted keys, redacted) at the playback, metadata, SRM, recording, schedule, rewind and import decisions; the Log screen carries Android's exact wording (title "Log", "Filter by tag or text", Refresh/Clear/Share, the privacy note) and Share writes `radiodroid-log.txt`. |
| Near me | **No (Android-only)** | Needs Android location; the one drawer item not ported, documented in the rail. |
| WebDAV backup | **No** | Android/WorkManager feature; not ported. |
| Android Auto | **No (Android-only)** | Documented in Settings > Android Auto; desktop uses tray/menu bar/mini player/media keys. |
| Cast / notification / Pano Scrobbler MediaSession tags | **No (Android-only)** | Desktop has no Android MediaSession/notification; scrobbling goes directly to Last.fm/ListenBrainz. |
| Home-screen widget | **No (Android-only)** | — |
| MPD servers / proxy settings / external player / Wi-Fi warning / headset & Bluetooth resume / auto-play & auto-stop | **No** | Android-specific settings not ported; none are shown as fake switches. |
| Metadata separator setting, manual discovery selection, xmplaylist / StellarTunerLog | **No** | Ported metadata pipeline uses RadioDroid defaults and the bundled ScrobbleRadio catalogue; xmplaylist/StellarTunerLog not ported. |
| Dark/light theme | **Yes** | Appearance settings; light default matches Android light theme. Wallpaper dynamic colors are Android-only. |
| Menu bar, tray/menu-bar icon, mini player, media keys | **Yes (Desktop-native)** | Compose `MenuBar`, `Tray`, always-on-top mini player, Windows global media keys via `RegisterHotKey`; focus media keys elsewhere. |

## Tests and evidence

- Unit tests: **22 core suites / 86 tests, 0 failures** plus **1 JVM suite / 3 tests** (`validation/unit-tests-parity.txt` is the earlier phase's log; the current counts are re-run at the end of this phase and recorded in `validation/RESULTS.md`). New suites in this phase: `KexpPlaySynchronizerTest` (6), `HlsStreamRecorderTest` (6), `TimeshiftSpoolTest` (2), `SrmConfirmationTest` (5, including the bundled-engine fingerprint of a synthetic window), `EqualizerBandLevelsTest` (4), `LyricsTest` (5), `DiagnosticsLogTest` (15), `XtreamClientTest` (5).
- Live harness (`:composeApp:liveCheck`, real Radio Browser, real libVLC, real streams):
  - **Melodía 75 s run** (`validation/livecheck-melodia-hls.txt`): 20-minute-capable HLS playback, equalizer applied with the pipeline still running, **HLS recording 199,656 bytes `.ts` from the live CDN, played back through libVLC**, no invented track titles.
  - **Combined Radio Paradise run** (`validation/livecheck-combined2.txt`): rewind behind live and back (snapshot playback observed), time-shift clip saved (`… - 0.54.aac`), **headless OS-task capture process: 2,797,002-byte AAC + `.cue.txt` + schedule result RECORDED**, Xtream mock import with folder assignment.
  - Prior live checks still hold (ScrobbleRadio Spinitron discovery, custom endpoint, auth capture, long reconnect/track-change session, schedule Record now, playlist import/folders, backup round-trap).
- Windows package: rebuilt portable zip; size/SHA-256 recorded in `validation/RESULTS.md`.
- OS-task proof with the packaged executable: `scripts/verify-os-schedule.ps1` registers a real Task Scheduler entry that launches the packaged `RadioDroid.exe` headlessly while the app is closed; the result is recorded in `validation/RESULTS.md`.

## Remaining limitations (all of them)

1. **macOS and Linux are unverified on this Windows host.** The `.dmg` CI workflow is prepared on the **current** runners (macos-15/macos-26, the retired macos-13 label is gone) and now builds the SongRec dylib for aarch64 on the runner; it has **not been run** from this workspace, and no macOS runtime claim is made.
2. **Suzuki Recognition**: the engine is real and bundled, its request/confirmation rules are Android's, and the pipeline is unit-tested; a live on-air confirmation was not observed within the short live window — an honest negative, and the feature depends on Shazam's public catalogue answering.
3. **Melodía track metadata**: the station's own endpoint runs ahead of the audio and the freshness rule refuses it — as on Android; the desktop shows no song title for Melodía rather than a wrong one.
4. **No real Last.fm/ListenBrainz account** was contacted; capture-stub protocol verification only.
5. **WebDAV backup, MPD, proxy, external player, Android Auto/Cast/widget/MediaSession, xmplaylist/StellarTunerLog** remain unported; the macOS launchd / Linux systemd timers of the OS scheduling follow the same contract but are not wired.
6. **Click-through UI automation** of every dialog is still not scripted; the main screens are captured from the packaged app and the backend workflows are exercised through the live harness and unit tests.
