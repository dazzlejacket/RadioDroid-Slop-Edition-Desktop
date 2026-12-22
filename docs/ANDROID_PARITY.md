# Android parity: RadioDroid Slop Edition vs RadioDroid Desktop

**Date:** 2026-12-21
**Android reference:** running `net.programmierecke.radiodroid2` v0.86.913-morckx on the connected Moto G Power 5G (Android, 1080x2400), screenshots in `validation/android-*.png`.
**Desktop reference:** `radiodroid-desktop/` built on Windows 11 (packaged portable zip, 2560x1640 physical at 200% display scale); screenshots in `validation/desktop-parity-*.png` and side-by-side composites `validation/parity-*.png`.
**Scope rule:** re-use the ported Android logic in `:core`; Android-only platform integrations are documented, not faked with disabled controls.

## Screens compared while running

| Screen | Android running screenshot | Windows running screenshot | Side-by-side |
|---|---|---|---|
| Stations (Top Click) | `android-stations-topclick.png` | `desktop-parity-stations.png` | `parity-stations.png` |
| Favorites | `android-favorites.png` | `desktop-parity-favorites.png` | `parity-favorites.png` |
| History | `android-main.png` (History tab) | `desktop-parity-history.png` | `parity-history.png` |
| Settings (categories) | `android-settings.png`, `android-settings-playback.png`, `android-settings-metadata.png`, `android-settings-recording.png`, `android-settings-appearance.png`, `android-settings-advanced.png` | `desktop-parity-settings.png` | `parity-settings.png` |
| Drawer | `android-drawer.png` | desktop navigation rail in every Windows screenshot | — |
| Desktop-only parity screens | — | `desktop-parity-alarm.png`, `desktop-parity-folders.png`, `desktop-parity-recordings.png`, `desktop-parity-scheduled.png`, `desktop-parity-import.png`, `desktop-parity-imported.png`, `desktop-parity-addstation.png`, `desktop-parity-search.png` | — |

The desktop screenshots were taken from the packaged Windows build launched in a fresh temporary data directory seeded with real Radio Browser top-click stations, folders, history, one alarm and one schedule. The Android screenshots were taken on the connected device without changing its settings.

## Visual identity

Aligned with `radiodroid-modern/app/src/main/res/values/colors.xml` and its Material 3 Expressive styles:

- **Light scheme is the default** (dark toggle retained): background `#F8F7FC`, primary `#125688`, secondary-container `#D3E4FF` selection pills, white player surface, `#ECEAF4` thumbnail/tag surface, `#5F606B` secondary text; dark scheme uses Android's `#121318`, `#1A1C22`, `#5AAAE0`.
- Top bar with rounded app icon tile and large bold screen title, pill search field, category chips with tonal selection, rounded 14dp artwork tiles, bold 16sp card titles, 13sp secondary line with country flag + bitrate + location/language, 12sp tags line, rounded tonal Play buttons, circular primary-container play button in the now-playing bar.
- Desktop adaptation: the Android navigation drawer/bottom bar becomes a persistent desktop navigation rail with the same items and order (Stations, Favorites, History, Alarm, Settings, divider, Folders, Recordings, Scheduled recordings, Import, Imported Stations, Add station, Search); the Android mini-player becomes a bottom now-playing bar plus always-on-top mini-player window.

## Feature matrix

Legend: **Yes** implemented and tested; **Adapted** desktop equivalent; **No** not ported (documented below, no fake control).

| Android area / feature | Desktop status | Notes |
|---|---|---|
| Stations directory: Local, Top Click, Top Vote, Changed Lately, Trending, Search | **Yes** | Live Radio Browser mirrors via ported `DirectoryAccess`; Local = favorites + imported, sorted by name. |
| Station artwork / favicons | **Yes** | Downloaded into artwork cache, shown in Station and now-playing artwork; fallback radio icon. |
| Country flags, bitrate, location/language, tags | **Yes** | Flag emoji from country code; state/country/language; format details expandable. |
| Play / pause / stop / reconnect, volume, mute | **Yes** | VLCJ/libVLC, ported `ReconnectController`. |
| Metadata: Automatic ICY/ID3, Custom JSON/XML/TEXT endpoint | **Yes** | Ported normalizer, tracker, custom parser and freshness; per-station editor. |
| ScrobbleRadio 119-station catalogue and filtering | **Yes** | Ported registry + parsers (JSON-path, Spinitron, NPR, KEXP, Icecast/SHOUTcast, WHSN, Melodía, AzuraCast/Infomaniak), exact stream/homepage match, stale/audio-identity rejection; live 88Nine test passed. |
| Favorites add/remove + Undo | **Yes** | Undo button on Favorites after removal. |
| Favorite folders (nested, create/rename/delete, cycle-safe move, station assignment) | **Yes (Adapted)** | Ported FolderManager rules into desktop core; Favorites chips, folder button per station, Folders screen. No Android multi-select grid on Folders screen. |
| History (stations + per-station track expansion, clear) | **Yes** | Grouped by station; expand shows tracks with album/source/rule/time. |
| Track metadata overrides per station | **Yes** | CUSTOM endpoint editor; Automatic/ CUSTOM; SRM_ONLY disabled. |
| SRM_ONLY / Suzuki Recognition | **No (disabled by design)** | Never falls back to channel/stream metadata; saving rejected, imported SRM plays audio without metadata/history/scrobbles. |
| Album artwork | **Yes** | Custom artwork hint, Last.fm search when key present, MusicBrainz Cover Art fallback, station favicon. |
| Last.fm + ListenBrainz auth and scrobbling | **Yes (protocol-tested)** | Ported policy/clients; auth via OS vault; live tests use local capture server, no real user account verified. |
| Sleep timer | **Yes (Desktop-adapted)** | 15/30/60 min/Off in Settings > Playback. |
| Radio alarm | **Yes (Desktop-adapted)** | Alarm screen CRUD, daily/weekly/one-time; runs while desktop app is open (Android uses AlarmManager). |
| Stream recording | **Yes** | Second HTTP stream capture, container sniffing (MP3/AAC/OGG/FLAC), RadioDroid file naming, play/delete. HLS recording is not supported and is rejected with a message. |
| Recording timeline / cue sheets | **Yes** | Ported `RecordingTimeline`, `CueSheetReader`, `RecordingFileNaming`; writes `.cue.txt`, shows timeline entries, live recording/playback verified. |
| Scheduled recordings | **Yes (Desktop-adapted)** | Daily/weekly/one-time, duration, padding before/after, enable/disable, edit/delete, Record now; persisted; fires only while desktop app is running (Android uses AlarmManager/foreground service). |
| Rewind / time-shift / pre-recording | **No** | Android ring-buffer feature; documented in Settings > Recording & Rewind, no placeholder controls. |
| Import M3U/M3U8, PLS, OPML, Radio Browser JSON from file or URL | **Yes** | Ported parsers, duplicate-free merge into Imported Stations; live local-playlist URL test passed. |
| Add station manually | **Yes** | Name + stream URL + optional homepage; persisted in Imported Stations. |
| Imported Stations screen | **Yes** | Play/favorite/metadata/remove; also included in Local. |
| Import Xtream Codes / top-category picker | **No** | Android-specific workflow not ported; stated in Import screen. |
| Near me | **No** | Needs Android location; not ported. |
| Search screen | **Yes** | Live Radio Browser search; same station cards. |
| Backup/restore `.rdbackup` and settings-only JSON | **Yes** | Android-compatible schema; includes favorites, imported stations, folders + assignments, metadata configs, settings, history, recording schedules and desktop alarms extension. Credentials never exported/decrypted. |
| WebDAV backup | **No** | Android/WorkManager feature; not ported. |
| Android Auto | **No (Android-only)** | Documented in Settings > Android Auto; desktop uses tray/menu bar/mini player/media keys. |
| Cast / notification / Pano Scrobbler MediaSession tags | **No (Android-only)** | Desktop has no Android MediaSession/notification; scrobbling goes directly to Last.fm/ListenBrainz. |
| Home-screen widget | **No (Android-only)** | — |
| Equalizer | **No** | Not yet ported; stated in Advanced. |
| Lyrics lookup (LRCLIB) | **No** | Not yet ported; stated in Advanced. |
| MPD servers / proxy settings / external player / Wi-Fi warning / headset & Bluetooth resume / auto-play & auto-stop | **No** | Android-specific settings not ported; none are shown as fake switches. |
| Metadata separator setting, manual discovery selection, xmplaylist / StellarTunerLog | **No** | Ported metadata pipeline uses RadioDroid defaults and bundled ScrobbleRadio catalogue; xmplaylist/StellarTunerLog not ported. |
| Statistics, in-app Diagnostics log viewer, About | **No** | Not yet ported; Android-only diagnostics remain on Android. |
| Dark/light theme | **Yes** | Appearance settings; light default matches Android light theme. Wallpaper dynamic colors are Android-only. |
| Menu bar, tray/menu-bar icon, mini player, media keys | **Yes (Desktop-native)** | Compose `MenuBar`, `Tray`, always-on-top mini player, Windows global media keys via `RegisterHotKey`; focus media keys elsewhere. |

## Tests and evidence

- Unit tests: **15 core suites / 38 tests** + **1 JVM suite / 3 tests**, 0 failures (`validation/unit-tests-parity.txt`). New in this phase: `FolderManagerTest`, `RecordingPipelineTest` (including a real local HTTP stream recorder and AAC stop test), `ImportAndScheduleTest`, extended backup schema test.
- Live harness (`validation/livecheck-parity.txt`, 45 s real Radio Paradise Main Mix): playback, ICY metadata, reconnect-ready pipeline, local-capture scrobble protocol, **recording 1,477,029 bytes AAC**, cue sheet with track timeline, **recorded file played back through libVLC** (`inputBytesRead=145408`), folder create/move/delete, M3U URL import (2 stations), imported-station removal, and radio-alarm/persistence checks. The earlier `livecheck-schedule.txt` run verified `Record now`/scheduled recording workflow (`in_progress`, saved result), and `livecheck-discovery.txt` verified the live ScrobbleRadio Spinitron connector.
- Android device: screenshots captured from the running installed app; no Android source or settings were changed by this phase. The Android build in `radiodroid-modern` was also run (`:app:assembleFreeDebug`): APK `RadioDroid-free-debug-DEV-0.86.913-morckx-68a082f1.apk`, 20,754,160 bytes, SHA-256 `FAA16869FCEAA955F304B5AFD9161CAF820D1C23060E08BF1156CCC5586517C3` at the end of that build (built from the current working tree, including pre-existing uncommitted Android work that was left untouched). Log: `validation/android-build.txt`. **Note:** a concurrent Android session later rebuilt over the same output path; immediately after this phase the file was 20,578,952 bytes / SHA-256 `46D4981DF34460280CC00CCF6D3B6B11F7F62B7E01FCD4E28B1480D555B53D97` and may change again.
- Windows package: rebuilt portable zip (`validation/RESULTS.md` §6 has size/SHA-256).

## Remaining limitations

1. **Not 100% Android parity.** The matrix above lists every unimplemented Android feature; the major gaps are Suzuki Recognition (disabled by design), rewind/time-shift/pre-recording, equalizer, lyrics, Android Auto/Cast/widget/MediaSession, Xtream Codes/top-category import, Near me, WebDAV, MPD/proxy/external-player settings, xmplaylist/StellarTunerLog, statistics/diagnostics viewer.
2. **macOS and Linux are unverified on this Windows host.** macOS `.dmg` packaging/CI workflow is prepared but not run/pushed; no macOS runtime claim.
3. **No real Last.fm/ListenBrainz account** was contacted; protocol capture only.
4. **No click-through UI automation** of every dialog; screen captures show the packaged app's main screens; backend workflows were exercised through the live harness.
5. **Scheduled recordings and alarms only fire while the desktop app is running**, unlike Android's system alarms/foreground service. HLS streams cannot be recorded.
6. **Android build reflects concurrent working-tree edits** in `radiodroid-modern` that were present before this phase; they were not modified or committed here.
