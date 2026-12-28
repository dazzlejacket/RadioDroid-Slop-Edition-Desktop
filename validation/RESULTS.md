# RadioDroid Desktop ‚Äî validation results

**Date:** 2026-12-20
**Host:** Microsoft Windows 11 Home (10.0.26300, 64-bit)
**Toolchain:** JDK 17.0.20.1 (Temurin), Gradle wrapper 9.7.1, Kotlin 2.4.21,
Compose Multiplatform 1.13.0, VLC 3.0.24 (libVLC 3.0.24, 64-bit)
**Product:** `radiodroid-desktop/` (separate local Git repository;
`radiodroid-modern/`, the top-level `app/` baseline and RadioVentana were not
changed and no Android/ADB tooling was used)

All commands below were run from the workspace root with:

```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
```

## 1. Unit tests and compilation

Command:

```powershell
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' `
  ':core:test' ':composeApp:jvmTest' ':composeApp:compileKotlinJvm' '--console=plain'
```

Result: **BUILD SUCCESSFUL**

- `:core:test` ‚Äî 9 suites, **19 tests, 0 failures, 0 errors, 0 skipped**
  - `AppStoreTest` (2)
  - `ArtworkServiceTest` (1) ‚Äî local HTTP artwork cache; rejects HTML/error/file URLs
  - `CustomMetadataServiceTest` (2) ‚Äî local HTTP JSON mapping, freshness and URL validation
  - `IcyMetadataReaderTest` (1)
  - `Id3MetadataParserTest` (2)
  - `MetadataPipelineTest` (3)
  - `RadioBrowserClientTest` (2)
  - `ScrobbleEngineTest` (2) ‚Äî ported policy + Last.fm/ListenBrainz clients against local HTTP
  - `ReconnectControllerTest` (4) ‚Äî ported retry budget/backoff/pause/periodic decisions
- `:composeApp:jvmTest` ‚Äî 1 suite, **1 test, 0 failures**
  - `CredentialVaultTest` ‚Äî DPAPI round-trip and ciphertext (no plaintext secret) check on Windows
- `:composeApp:compileKotlinJvm` ‚Äî successful

## 2. Live verification harness

The harness (`composeApp/src/jvmMain/.../LiveCheck.kt`, Gradle task
`:composeApp:liveCheck`) creates a temporary data directory, browses the real
Radio Browser directory, plays a real station with real libVLC, reads real ICY
metadata, and runs the real metadata/scrobble/reconnect pipeline. Last.fm and
ListenBrainz calls are pointed at a local HTTP capture server for protocol
verification; no real user account was contacted, and only counts/statuses are
recorded (keys, session keys, tokens and signatures are redacted).

### 2.1 Extended real live session with track change, reconnect and scrobble (360 s)

Evidence: [`livecheck-extended.txt`](livecheck-extended.txt)

Command (abridged; all values were environment variables):

```powershell
$env:LIVE_DURATION_SECONDS = '360'
$env:LIVE_SEARCH = 'Radio Paradise'
$env:LIVE_STATION_MATCH = 'Radio Paradise Main Mix'
$env:LIVE_MIN_SCROBBLE_SECONDS = '30'
$env:LIVE_RECONNECT_AT_SECONDS = '150'
$env:LIVE_CUSTOM_CHECK = '0'
$env:LIVE_AUTH_CHECK = '0'
$env:LIVE_CAPTURE_SCROBBLE = '1'
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:liveCheck' '--console=plain'
```

Observed result (from `LIVE_CHECK_RESULT` and the log):

```
LIVE_CHECK_RESULT ok=true vlcAvailable=true playingObserved=true metadataObserved=true
tracks=2 trackChanges=true artworkObserved=true customCheck=false customObserved=false
maxHistory=2 maxListened=202 maxInputBytes=8783697 maxDecodedAudio=18167
maxBuffersPlayed=9083 reconnectAttempted=true reconnectObserved=false
reconnectReturnedPlaying=true error=null scrobbleRecords=8
capture=[lastfm-nowplaying:2,listenbrainz-nowplaying:2,lastfm-scrobble:2,listenbrainz-single:2]
duration=360s
```

Key log lines:

- Directory: `LIVE_CHECK directory stations=52 mirror=all.api.radio-browser.info cached=false error=null`
- Station: `Radio Paradise Main Mix (EU) 320k AAC`
- Real track 1: `Ladytron - Kingdom Undersea` (history at t=1s, now-playing
  accepted, scrobble accepted at t=32s after the 30 s minimum)
- Manual reconnect requested at t=150s:
  `LIVE_CHECK reconnect requested t=150s state=Reconnecting...`
  and `LIVE_CHECK reconnect returned to Playing t=152s`
- Real track change at t=204s:
  `Elvis Costello - This Year's Girl` (new now-playing at t=204s, scrobble
  accepted at t=234s)
- Audio stats grew throughout; final `inputBytesRead=8783697`,
  `decodedAudio=18167`, `audioBuffersPlayed=9083`, state `PLAYING`
- `scrobbleRecords=8` = 2 now-playing + 2 scrobbles for each of Last.fm and
  ListenBrainz, all accepted by the local capture server. The reconnect did
  **not** produce a duplicate scrobble for the continuing track.

### 2.2 Playback through the bundled VLC runtime from the portable package (45 s)

Evidence: [`livecheck-bundled.txt`](livecheck-bundled.txt)

The portable zip was extracted to a temporary folder and the harness was
pointed at the bundled `vlc/` directory:

```powershell
$env:RADIODROID_VLC_DIR = '<extracted>\RadioDroid\vlc'
$env:LIVE_DURATION_SECONDS = '45'
$env:LIVE_SEARCH = 'Radio Paradise'
$env:LIVE_STATION_MATCH = 'Radio Paradise Main Mix'
$env:LIVE_MIN_SCROBBLE_SECONDS = '20'
$env:LIVE_RECONNECT_AT_SECONDS = '15'
$env:LIVE_CAPTURE_SCROBBLE = '1'
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:liveCheck' '--console=plain'
```

Observed result:

```
LIVE_CHECK vlcAvailable=true backend='VLCJ / libVLC (bundled: ...\RadioDroid\vlc)' error=null
LIVE_CHECK history+ t=1s artist='Pet Shop Boys' title='West End Girls' source=STREAM rule='artist_track_separator'
LIVE_CHECK reconnect requested t=15s state=Reconnecting...
LIVE_CHECK reconnect returned to Playing t=17s
LIVE_CHECK_RESULT ok=true playingObserved=true metadataObserved=true tracks=1
trackChanges=false artworkObserved=true maxHistory=1 maxListened=44
maxInputBytes=1581900 maxDecodedAudio=2661 maxBuffersPlayed=1330
reconnectAttempted=true reconnectObserved=false reconnectReturnedPlaying=true
error=null scrobbleRecords=4
capture=[lastfm-nowplaying:1,listenbrainz-nowplaying:1,lastfm-scrobble:1,listenbrainz-single:1]
duration=45s
```

### 2.3 Credential flows and vault (local capture server)

Evidence: [`livecheck-auth.txt`](livecheck-auth.txt)

Command:

```powershell
$env:RADIODROID_VLC_DIR = '<extracted>\RadioDroid\vlc'
$env:LIVE_AUTH_CHECK = '1'
$env:LIVE_AUTH_ONLY = '1'
$env:LIVE_CAPTURE_SCROBBLE = '0'
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:liveCheck' '--console=plain'
```

Observed result:

```
LIVE_CHECK auth lastFmConnected=true vault='Windows DPAPI (current user)' note='Connected. Last.fm scrobbling is enabled.'
LIVE_CHECK auth listenBrainzConnected=true note='Token validated. ListenBrainz submitting is enabled.'
LIVE_AUTH_RESULT ok=true lastFmConnected=true listenBrainzConnected=true plaintextAbsent=true vaultExists=false authTraffic=[lastfm-auth:1,listenbrainz-validate:1] disconnected=true
```

The real `LfmApiClient.getMobileSession`, `ListenBrainzApiClient.validateToken`
and `CredentialVault` (DPAPI current user) paths ran against local stub
responses. The vault file was verified to contain no plaintext password,
session key or token, and disconnect removed the stored credentials.

### 2.4 Custom station metadata endpoint (local HTTP fixture)

Evidence: [`livecheck-custom.txt`](livecheck-custom.txt)

Command:

```powershell
$env:RADIODROID_VLC_DIR = '<extracted>\RadioDroid\vlc'
$env:LIVE_CUSTOM_CHECK = '1'
$env:LIVE_DURATION_SECONDS = '25'
$env:LIVE_SEARCH = 'Radio Paradise'
$env:LIVE_STATION_MATCH = 'Radio Paradise Main Mix'
$env:LIVE_CAPTURE_SCROBBLE = '0'
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:liveCheck' '--console=plain'
```

Observed result: the harness served a local JSON endpoint
(`http://127.0.0.1:<port>/nowplaying`) configured as the station's CUSTOM
metadata source with dot-path mappings. While real station audio played:

```
LIVE_CHECK custom metadata observed t=1s source=CUSTOM_URL/recent rule=explicit_artist
LIVE_CHECK final state=Playing title='Local Metadata Title' artist='Local Metadata Artist'
  album='Local Album' source=CUSTOM_URL/recent rule=explicit_artist
LIVE_CHECK_RESULT ok=true ... customCheck=true customObserved=true maxHistory=1
maxListened=24 maxInputBytes=1376312 ... scrobbleRecords=0
```

The titles come from the local test fixture (not a real station's metadata);
the audio, playback backend and poll/freshness pipeline are real.

## 3. Portable Windows package

Artifact built with:

```powershell
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:packagePortableZip' '--console=plain'
```

- File:
  `radiodroid-desktop/composeApp/build/compose/binaries/main/RadioDroid-1.0.0-windows-x64-portable.zip`
- Size: **162.1 MB**
- SHA-256: `2020E5A030EF42A0D0069760CA11063FDA2C6C996E55603C14EEE3109679A579`
- Contents verified: `RadioDroid/RadioDroid.exe`, Compose JVM runtime,
  bundled `vlc/libvlc.dll`, `vlc/libvlccore.dll`, `vlc/plugins/**`,
  `vlc/COPYING.txt`, `portable-README.txt`, `LICENCE`.
- Smoke launch from an extracted copy in a different temporary directory (with
  a non-image working directory): window titled `RadioDroid Desktop` opened
  after 4.5 s, process responsive, and the loaded modules were
  `<extracted>\RadioDroid\vlc\libvlc.dll` and
  `<extracted>\RadioDroid\vlc\libvlccore.dll` (the bundled runtime, not the
  system VLC install).
- UI screenshot: [`desktop-browse.png`](desktop-browse.png) ‚Äî Material 3 dark
  theme, real Radio Browser top-clicked station list and now-playing bar.
- Note: the package built in this workspace embeds the Last.fm application API
  key from the untracked `radiodroid-desktop/local.properties`. The key/secret
  are not committed; rebuild with your own key if publishing a package.

## 4. Honest limits

- **No real Last.fm or ListenBrainz account was used.** Sign-in, token
  validation, now-playing and scrobble HTTP requests were verified against a
  local capture server and in unit tests. Real user-account scrobbles were not
  verified because no user credentials were available or entered.
- **No automated click-through of the packaged window.** The packaged window
  was launched and inspected, and the same backend/VLC runtime was exercised
  headlessly by `LiveCheck` with real audio, metadata, reconnect and scrobble
  capture. UI dialogs (auth forms, metadata editor, favourites, history,
  settings) were compiled and wired but not driven by UI automation.
- **macOS and Linux were not built or run.** Feasibility notes and gaps are in
  [`../docs/PLATFORM_FEASIBILITY.md`](../docs/PLATFORM_FEASIBILITY.md); on
  non-Windows platforms the credential vault currently falls back to an
  unencrypted owner-only file.
- **Suzuki/SongRec recognition is not implemented** and is intentionally
  separate; `SRM_ONLY` reports unavailable and falls back to stream metadata.
  See [`../docs/SUZUKI_RECOGNITION.md`](../docs/SUZUKI_RECOGNITION.md).
- Other stations/protocols (HLS, exotic codecs) were not exhaustively tested;
  the live runs used Radio Paradise Main Mix (EU) 320k AAC, a real
  Radio Browser stream.

---

## 5. macOS-first update, vault, SRM_ONLY, ScrobbleRadio and Android backup (2026-12-20)

This section records the follow-up changes on the same Windows 11 host. It
supersedes the earlier package hash, the earlier vault-fallback statement and
the earlier SRM_ONLY fallback statement; the earlier session logs remain above
as history of the first prototype build.

### 5.1 Unit tests (rebuilt)

Command:

```powershell
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' `
  ':core:test' ':composeApp:jvmTest' ':composeApp:compileKotlinJvm' `
  '--rerun-tasks' '--console=plain'
```

Result: **BUILD SUCCESSFUL**, log [`unit-tests-rebuild.txt`](unit-tests-rebuild.txt).

- `:core:test`: **12 suites, 29 tests, 0 failures, 0 errors, 0 skipped**
  - existing 9 suites / 19 tests
  - `StationMetadataConfigPolicyTest` (3) ‚Äî AUTOMATIC/CUSTOM/SRM_ONLY policy;
    SRM_ONLY is unavailable and does not use stream/custom metadata.
  - `PortableBackupInterchangeTest` (3) ‚Äî Android portable backup schema,
    settings typed entries, custom metadata array, no sensitive keys,
    settings-only import, skipped encrypted credentials, corrupt/missing entry
    rejection.
  - `ScrobbleRadioServiceTest` (4) ‚Äî 119 bundled connectors, exact-stream and
    unambiguous homepage matching, JSON-path mapping/cleaning/filters/stale
    rejection, Spinitron/KEXP/NPR parsers, audio-identity flag.
- `:composeApp:jvmTest`: **1 suite, 3 tests, 0 failures** ‚Äî
  `CredentialVaultTest`: Windows DPAPI round-trip/ciphertext, macOS Keychain
  single-item + cached-load fake runner, macOS/Linux native-store failure
  fallback to owner-only file, Linux secret-tool flow.

### 5.2 SRM_ONLY disabled (never substitutes channel metadata)

Evidence: [`livecheck-srm.txt`](livecheck-srm.txt)

Command (environment): `LIVE_SRM_CHECK=1`, `LIVE_DURATION_SECONDS=25`,
`LIVE_SEARCH='Radio Paradise'`, `LIVE_STATION_MATCH='Radio Paradise Main Mix'`,
`LIVE_MIN_SCROBBLE_SECONDS=20`, `LIVE_BACKUP_CHECK=1`,
`LIVE_CAPTURE_SCROBBLE=1`.

Observed:

```
LIVE_CHECK scrobbleRadioConnectors=119
LIVE_CHECK srm seed 'Imported 0 favourites, 0 history entries, 1 metadata sources and 1 settings from srm-seed.json'
LIVE_CHECK srm editorRejected=true note='Suzuki Recognition (SRM_ONLY) is not available on desktop. No stream or channel metadata is used for this station.'
LIVE_CHECK t=25s state=Playing title='Radio Paradise Main Mix (EU) 320k AAC' artist='' source=/ ... history=0 tracks=0 ... scrobbles=0 ... maxInputBytes=1370505
LIVE_CHECK_RESULT ok=true ... srmCheck=true srmClean=true ... maxHistory=0 maxListened=23 maxInputBytes=1370505 maxDecodedAudio=2075 maxBuffersPlayed=1037 ... scrobbleRecords=0 backupOk=true duration=25s
```

An imported `SRM_ONLY` station config played real audio for 25 s with no ICY,
custom, VLC-title or discovery metadata: title stayed the station name, artist/
source/streamTitle stayed empty, history and scrobble records stayed 0, and the
editor rejected a direct SRM_ONLY save. Portable backup round-trip also passed.

### 5.3 Real ScrobbleRadio connector discovery (Spinitron)

Evidence: [`livecheck-discovery.txt`](livecheck-discovery.txt)

Command (environment): `LIVE_DURATION_SECONDS=25`, `LIVE_SEARCH='Milwaukee'`,
`LIVE_STATION_MATCH='88Nine Radio Milwaukee'`, `LIVE_MIN_SCROBBLE_SECONDS=20`,
`LIVE_BACKUP_CHECK=1`, `LIVE_CAPTURE_SCROBBLE=1`.

Observed: Radio Browser returned the real station; the exact stream URL
(`https://wyms.streamguys1.com/live?platform=88nine`) matched bundled
connector `scrobbleradio-88nine` (Spinitron):

```
LIVE_CHECK history+ t=1s station='WYMS 88Nine Radio Milwaukee' artist='√Åsgeir' title='King And Cross' album='In The Silence' source=DISCOVERY rule='explicit_artist'
LIVE_CHECK t=1s ... title='King And Cross' artist='√Åsgeir' source=DISCOVERY/recent ... discovery=[connector=scrobbleradio-88nine fetched='√Åsgeir - King And Cross']
LIVE_CHECK scrobble+ t=21s ... status=accepted ...
LIVE_BACKUP_RESULT ok=true ... parsedSource=portable parsedFavorites=1 parsedHistory=1 ...
LIVE_CHECK_RESULT ok=true ... metadataObserved=true tracks=1 artworkObserved=true ... scrobbleRecords=4 backupOk=true capture=[lastfm-nowplaying:1,listenbrainz-nowplaying:1,lastfm-scrobble:1,listenbrainz-single:1] duration=25s
```

(An earlier ad-hoc KEXP check matched connector `kexp` by exact stream, but the
live KEXP API record was older than the 6-minute freshness window and was
correctly rejected; the 88Nine run above is the accepted live discovery run.)

### 5.4 Auth-only vault and custom metadata checks (rebuilt)

- **Auth** ([`livecheck-auth.txt`](livecheck-auth.txt)): command with
  `LIVE_AUTH_CHECK=1`, `LIVE_AUTH_ONLY=1`, `LIVE_CAPTURE_SCROBBLE=0`
  (no pre-seeded credentials so the real auth calls run against the local
  capture server). Result:

  ```
  LIVE_AUTH_RESULT ok=true lastFmConnected=true listenBrainzConnected=true plaintextAbsent=true vaultExists=false authTraffic=[lastfm-auth:1,listenbrainz-validate:1] disconnected=true
  ```

  Vault description was `Windows DPAPI (current user)`, the file held no
  plaintext session key/token/password, and disconnect cleared it.
- **Custom metadata** ([`livecheck-custom.txt`](livecheck-custom.txt)):
  `LIVE_CUSTOM_CHECK=1`, 25 s, Radio Paradise Main Mix (EU) 320k AAC, local
  JSON fixture. Result `ok=true customCheck=true customObserved=true`,
  `source=CUSTOM_URL/recent`, album/artist/title from fixture, 4 accepted
  scrobble protocol records, backup round-trip with 1 metadata source.

### 5.5 Long live session (260 s, track change, reconnect, backup)

Evidence: [`livecheck-rebuild.txt`](livecheck-rebuild.txt)

Command (environment): `LIVE_DURATION_SECONDS=260`,
`LIVE_SEARCH='Radio Paradise'`, `LIVE_STATION_MATCH='Radio Paradise Main Mix'`,
`LIVE_MIN_SCROBBLE_SECONDS=30`, `LIVE_RECONNECT_AT_SECONDS=100`,
`LIVE_BACKUP_CHECK=1`, `LIVE_CAPTURE_SCROBBLE=1`.

Observed:

```
LIVE_CHECK history+ t=1s ... artist='Kent' title='Musik Non Stop' source=STREAM
LIVE_CHECK reconnect requested t=100s state=Reconnecting...
LIVE_CHECK reconnect returned to Playing t=102s ...
LIVE_CHECK history+ t=130s ... artist='Rhye' title='Fatal' source=STREAM
LIVE_BACKUP_RESULT ok=true exported='Exported 1 favourites, 2 history entries, 0 metadata sources and settings to live-check.rdbackup' imported=... parsedSource=portable parsedFavorites=1 parsedHistory=2 removed=true restored=true historyAfter=2
LIVE_CHECK_RESULT ok=true ... tracks=2 trackChanges=true artworkObserved=true ... maxHistory=2 maxListened=130 maxInputBytes=6781136 maxDecodedAudio=13857 maxBuffersPlayed=6928 ... reconnectReturnedPlaying=true error=null scrobbleRecords=8 backupOk=true capture=[lastfm-nowplaying:2,listenbrainz-nowplaying:2,lastfm-scrobble:2,listenbrainz-single:2] duration=260s
```

### 5.6 Windows portable package (rebuilt)

Command:

```powershell
& '.\radiodroid-desktop\gradlew.bat' -p 'radiodroid-desktop' ':composeApp:packagePortableZip' '--console=plain'
```

- File: `radiodroid-desktop/composeApp/build/compose/binaries/main/RadioDroid-1.0.0-windows-x64-portable.zip`
- Size: **170,440,335 bytes (162.5 MB)**
- SHA-256: `F70E898C29AA1EBD41BCBAF0B1F37AED0CA9DBEE99EF391AEF08BBAB0EAD2E88`
- Extracted to a fresh temporary folder and launched from a non-image working
  directory: the Compose launcher stub spawned the child `RadioDroid.exe`; the
  window titled `RadioDroid Desktop` opened (16.8 s cold start on this run) and
  was responsive. Loaded modules were
  `<extracted>\RadioDroid\vlc\libvlc.dll` and
  `<extracted>\RadioDroid\vlc\libvlccore.dll` from the extracted package, not
  the system VLC installation.
- Screenshot (captured with `PrintWindow` to avoid desktop overlap):
  [`desktop-browse-rebuild.png`](desktop-browse-rebuild.png) ‚Äî Material 3 dark
  Slop Edition UI, native menu bar (`File`, `Playback`, `View`) and real Radio
  Browser top-clicked stations.
- The package embeds the Last.fm application key from untracked
  `local.properties` as in the previous build; keys are never committed.

### 5.7 macOS packaging and CI (not run here)

- Added macOS `.dmg` target, VLC.app staging (`lib/libvlc.dylib`,
  `lib/libvlccore.dylib`, `plugins/`), `.app/Contents/Resources/vlc` bundling,
  `LICENCE` copy and `packageDmg` dependency in `composeApp/build.gradle`.
- Added `.github/workflows/macos-ci.yml` (macos-13 and macos-14): JDK 17,
  VLC cask, tests, `createDistributable` + `packageDmg`, bundle verification
  and DMG artifact upload.
- **Not executed**: workflow is local and unpushed; no macOS host was used, so
  the macOS build, DMG and runtime are unverified on this host.

### 5.8 Honest limits of this update

- No real Last.fm or ListenBrainz user account was contacted; all scrobble
  traffic went to a local capture server. Real-account verification still
  needs user credentials/authorization.
- Android was not run or modified and ADB was not used. The exported
  `.rdbackup` schema matches Android's `PortableBackupFormat` /
  `SettingsBackupHelper` / `DataRadioStation` shapes (unit tested), and desktop
  round-trip was exercised live, but reading a desktop export inside the Android
  app was not tested on a device.
- GUI interaction is still not automated: the packaged window was opened and
  captured, but mini-player, tray/menu actions, settings toggles, file dialogs
  and Android backup import/export dialogs were not click-through tested.
  Windows global media-key registration compiled and ran at startup without
  crashing, but was not exercised with physical media keys; macOS/Linux
  media-key and menu-bar behaviour is unverified.
- macOS and Linux builds/runtime are unverified on this Windows host; macOS
  Keychain/Secret Service flows were tested with fake command runners only.
- SRM_ONLY remains unimplemented and disabled; no recognition is claimed.

---

## 6. Android parity phase (2026-12-21)

Full matrix and honest gap list: [`../docs/ANDROID_PARITY.md`](../docs/ANDROID_PARITY.md).

### 6.1 What was added

- Slop Edition visual alignment: Android light palette default (dark toggle kept),
  rounded logo/title top bar, pill search, category chips (Local, Top Click, Top
  Vote, Changed Lately, Trending), station cards with cached favicons, country
  flags, bitrate/location/language and tags, navigation rail mirroring the
  Android drawer, Android-style now-playing bar and circular play control.
- Favorites folders (ported `FolderManager` rules: nested folders, create, rename,
  cycle-safe move, delete moves children/stations to parent, per-station
  assignment, folder chips/filter, Undo removal).
- Alarm screen (CRUD, daily/weekly/one-time while app is running).
- Recordings screen: manual live stream recording, container sniffing and naming
  from RadioDroid `RecordingFileNaming`, `.cue.txt` sidecar from
  `RecordingTimeline`, timeline display, delete and playback of recorded files via
  libVLC.
- Scheduled recordings screen: daily/weekly/once, duration, padding before/after,
  enable/disable, edit/delete, Record now; persisted in the desktop data dir;
  timers run while the desktop app is open.
- Import from file/URL (ported `PlaylistFormatDetector`, `M3uImportParser`,
  `PlsImportParser`, `OpmlImportParser`, Radio Browser JSON), Add station and
  Imported Stations screens; Search screen.
- Settings grouped like Android (Playback + sleep timer, Metadata + Last.fm +
  ListenBrainz + scrobble log, Imports & Stations + backup, Recording & Rewind,
  Appearance, Android Auto note, Advanced) with a settings search filter.
- Backup `.rdbackup` extended with imported stations, folders/assignments,
  recording schedules and `desktopAlarms` (Android ignores the unknown root
  field); still no credential export/decryption.
- Android parity matrix and running screenshots (Android device + packaged
  Windows build), side-by-side composites.

### 6.2 Tests

- Unit tests (`unit-tests-parity.txt`): **15 core suites / 38 tests**, **1 JVM
  suite / 3 tests**, 0 failures/errors. New: `FolderManagerTest`,
  `RecordingPipelineTest` (local HTTP stream, MP3/AAC sniffing, user stop,
  timeline/cue round-trip), `ImportAndScheduleTest`, extended
  `PortableBackupInterchangeTest`.
- Live parity run (`livecheck-parity.txt`, 45 s Radio Paradise Main Mix):
  recording started at t=3 s and stopped at t=30 s ‚Üí 1,477,029-byte AAC file +
  `.cue.txt` timeline; recorded file played back through libVLC
  (`inputBytesRead=145408`, `decodedAudio=301`); Playlist URL import of 2 stations,
  folder create/move/delete and imported-station removal passed; backup round-trip
  passed; `LIVE_CHECK_RESULT ok=true ... recordingOk=true recordingPlayOk=true
  parityOk=true backupOk=true`.
- Schedule run (`livecheck-schedule.txt`): saved daily schedule, `Record now`
  started recording, schedule showed in progress, stop finished with recorded
  result, schedule deleted; `LIVE_SCHEDULE_RESULT ok=true`.
- Prior live checks still hold (ScrobbleRadio 88Nine discovery, SRM clean run,
  auth-only vault, custom metadata, long reconnect/track-change session).

### 6.3 Artifacts and screenshots

- **Windows portable zip:** `composeApp/build/compose/binaries/main/RadioDroid-1.0.0-windows-x64-portable.zip`,
  **170,836,622 bytes**, SHA-256
  `E40E8600A8F2B9C7DC0F167F971DC458E3B7881F25E7CA0543A3AD928F3C09A5`.
  Extracted and smoke-launched: window `RadioDroid Desktop` opened in 21.2 s on
  this run, responsive, loaded bundled `vlc/libvlc.dll` and `libvlccore.dll`.
- **Android APK (built from current `radiodroid-modern` working tree, not
  installed/modified):** `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.913-morckx-68a082f1.apk`,
  **20,754,160 bytes**, SHA-256
  `FAA16869FCEAA955F304B5AFD9161CAF820D1C23060E08BF1156CCC5586517C3` at the end of that build; build log `android-build.txt`. A concurrent Android session later rebuilt over the same output path (observed immediately after: 20,578,952 bytes, SHA-256 `46D4981DF34460280CC00CCF6D3B6B11F7F62B7E01FCD4E28B1480D555B53D97`), so the APK file may not match the build hash recorded here.
- **Android running screenshots:** `android-main.png` (History),
  `android-stations-topclick.png`, `android-favorites.png`,
  `android-settings.png`, `android-settings-playback.png`,
  `android-settings-metadata.png`, `android-settings-recording.png`,
  `android-settings-appearance.png`, `android-settings-advanced.png`,
  `android-drawer.png`.
- **Windows packaged screenshots:** `desktop-parity-stations.png`,
  `desktop-parity-favorites.png`, `desktop-parity-history.png`,
  `desktop-parity-alarm.png`, `desktop-parity-settings.png`,
  `desktop-parity-folders.png`, `desktop-parity-recordings.png`,
  `desktop-parity-scheduled.png`, `desktop-parity-import.png`,
  `desktop-parity-imported.png`, `desktop-parity-addstation.png`,
  `desktop-parity-search.png`.
- **Side-by-side composites:** `parity-stations.png`, `parity-favorites.png`,
  `parity-history.png`, `parity-settings.png`.

### 6.4 Honest limits of this phase

- Parity is **not 100%**: Android Auto/Cast/widget/MediaSession, Suzuki
  Recognition, rewind/time-shift/pre-recording, equalizer, lyrics, Xtream/top
  category import, Near me, WebDAV, MPD/proxy/external-player settings,
  xmplaylist/StellarTunerLog, statistics/diagnostics viewer and several Android
  platform settings remain unported (see `docs/ANDROID_PARITY.md`).
- Scheduled recordings and alarms only fire while the desktop app runs; HLS
  streams cannot be recorded (rejected with a message).
- No real Last.fm/ListenBrainz user accounts were contacted; capture-stub
  protocol verification only.
- UI dialogs/workflows were not click-through automated; screens were navigated
  by real mouse input on the packaged app for screenshots, while recording,
  scheduling, imports, folders and backup workflows were exercised through the
  live harness and unit tests.
- macOS and Linux remain unverified on this Windows host.
- The Android working tree had pre-existing and concurrent uncommitted changes
  (including new KEXP discovery files); this phase did not edit, stage or commit
  them. The Android APK was built from that working tree.


---

## 7. Real parity phase (2026-12-22)

The previous section called the state "parity" with a list of unported features. This phase implemented them, tested them against the real world, and reports the failures it found. Matrix and remaining gaps: [`../docs/ANDROID_PARITY.md`](../docs/ANDROID_PARITY.md).

### 7.1 Unit tests

Command: `:core:test :composeApp:jvmTest --console=plain` (log: [`unit-tests-final.txt`](unit-tests-final.txt)).

- `:core:test` ó **23 suites, 92 tests, 0 failures**. New suites: `KexpPlaySynchronizerTest` (6, ported from the Android working tree with the registry assertions), `HlsStreamRecorderTest` (6: ended TS playlist, master?variant fMP4 with init segment, live-edge following with a sliding window, encrypted refusal, parser rules), `TimeshiftSpoolTest` (2: spool + frame-aligned snapshot/tail bytes), `SrmConfirmationTest` (5, incl. the bundled engine fingerprinting a synthetic window deterministically), `EqualizerBandLevelsTest` (4), `LyricsTest` (5, against a local LRCLIB mock), `DiagnosticsLogTest` (15, ported redaction rules + ring buffer + DIAG line), `XtreamClientTest` (5, against a local mock account), plus the UTF-8-BOM test in `AppStoreTest`.
- `:composeApp:jvmTest` ó 1 suite, 3 tests, 0 failures.

### 7.2 KEXP (jumping metadata)

Root cause (found with the Android fix this workspace already had in its tree): the connector polled `/v2/plays/?limit=1` and published `results[0]` against the wall clock, so titles jumped ahead, regressed on jitter and scrobbled unplayed tracks. The desktop now ports `KexpPlayTimeline` + `KexpPlaySynchronizer` (5-play timeline, `now - 15 s` transport latency, monotonic watermark, airbreak without failure, 12-minute lease, direct archive.org artwork) and the registry points at `limit=5&format=json` with the `kexp.org` homepage match.

Live proof ([`livecheck-kexp.txt`](livecheck-kexp.txt), 75 s on the 160 k AAC mount): a **real on-air track transition** ó `Broken Bells - Good Luck` ? `Yeah Yeah Yeahs - Down Boy` at t=61 s ó with `LIVE_KEXP_RESULT ok=true titles=2 jumping=false`. The MP3 mount run ([`livecheck-kexp-mp3-mount-502.txt`](livecheck-kexp-mp3-mount-502.txt)) shows that endpoint answering **HTTP 502 server-side**; the timeline still emitted clean titles.

### 7.3 MelodÌa + HLS recording

The three stable CDN playlists (`idCDN=90/60/50`) are in the registry. Live proof:

- 75 s run ([`livecheck-melodia-hls.txt`](livecheck-melodia-hls.txt)): `LIVE_CHECK_RESULT ok=true` ó HLS playback, the equalizer applied with the pipeline running, **HLS recording 199,656 bytes `.ts` from the live CDN, played back through libVLC** (`LIVE_HLS_PLAYBACK ok=true`), no invented track titles.
- Extended playback: 590 s ([`livecheck-melodia-extended-segment1.txt`](livecheck-melodia-extended-segment1.txt)) + 570 s ([`-segment2.txt`](livecheck-melodia-extended-segment2.txt)) of continuous Playing; the split is the harness tool's timeout cap, not a stream failure. The instant.audio record stays ahead of the audio and the freshness rule refuses it ó as on Android.

### 7.4 Rewind, time shift, pre-recording, name format

Live proof ([`livecheck-combined.txt`](livecheck-combined.txt), Radio Paradise): the rewind went behind live at t=18 s (snapshot playback observed in the audio counters), returned to live at t=28 s, and the time-shift clip saved (`Ö - 0.54.aac`, the `M:SS` colon cleaned for Windows file names ó a live-run defect, fixed). The five Android recording settings (Name format, Pre recording, Enable rewind, Rewind button in mini player, Time shift buffer) carry Android's exact labels.

### 7.5 OS-scheduled recordings (survive app closure)

- In-process headless capture (combined run): `LIVE_HEADLESS_RESULT ok=true` ó 2,797,002-byte AAC + `.cue.txt`, schedule result RECORDED.
- **Packaged-app proof** ([`os-schedule-proof.txt`](os-schedule-proof.txt), via `scripts/verify-os-schedule.ps1`): a real Task Scheduler entry fired the packaged `RadioDroid.exe` with `--headless-record 1 --data-dir <temp>` **while no RadioDroid app was running**; the headless process recorded one minute of the live KEXP AAC stream ó `OS Task Probe (2026-12-22_09-06-48).aac` = **1,378,459 bytes** + `.cue.txt` ó and wrote `lastResult=1` (RECORDED). Two earlier attempts failed for honest reasons now fixed in the product: PowerShell's UTF-8 BOM broke the JSON seed (the store now skips a BOM, unit-tested), and the first probe stream was KEXP's broken MP3 mount (server-side 502).

### 7.6 Xtream and top categories

Live proof in the combined run: `LIVE_XTREAM_RESULT ok=true` ó mock account (auth, catalogue, category labels, m3u8 flag) imported under `Imported Playlists / 127.0.0.1 / Radio` with folder assignment; `Imported 2 and updated 0`. Top categories read the four Radio Browser lists into one import with one sub-folder per list. No real provider account was used ó the account is the user's to supply.

### 7.7 Equalizer, lyrics, statistics, log

- Equalizer: `LIVE_EQUALIZER_RESULT ok=true` on both the Radio Paradise and the MelodÌa runs (decoded audio kept flowing after the gains were applied). Storage rules unit-tested; libVLC's ten bands, off by default, no presets ó as Android.
- Lyrics: unit-tested against a local LRCLIB mock (exact match only, search scoring, LRC time codes stripped); the sheet and the settings entries carry Android's wording.
- Statistics: the Radio Browser `json/stats` screen behind Settings > Advanced ó captured on the device (`fresh-android/android-fresh-statistics.png`).
- Log: 15 DiagnosticsLogTest assertions over the ported LogRedactor rules; the screen carries Android's wording (All/Verbose filter chips were captured on the device: `fresh-android/android-fresh-log.png`).

### 7.8 Suzuki Recognition ó implemented core, open PCM tap

Engine (C-ABI `songrecfp.dll`, 223,744 bytes, SHA-256 `C81A4B16Ö`), provider, two-window confirmation and publication are implemented and unit-tested. The live runs found the honest blocker: **libVLC 3.0.24 never delivers decoded PCM to the audio callbacks on this host** ó the listener starts, amem is accepted, the media plays, and `chunks=0` across three wirings (shared factory `setOutput("amem")`, dedicated `--aout=amem` factory, per-media `:aout=amem`). Log: [`livecheck-srm-engine.txt`](livecheck-srm-engine.txt). No on-air recognition is claimed; SRM_ONLY stations stay metadata-clean. A likely fix is feeding the fingerprinter from the on-disk time-shift spool instead of a libVLC callback.

### 7.9 Package and visual comparison

- Windows portable zip: **171,226,759 bytes**, SHA-256 `6249ADE68F3E56057A550EE458EA875F6A7DD69C25804F60AD411308A64EF922`.
- Desktop screens captured from the running app into `fresh-desktop/` (12 screens via shortcuts and rail clicks). Android references: the committed 2026-12-21 set plus three 2026-12-22 binary-safe `adb pull` captures (`fresh-android/`). A first batch of 14 on-device captures was corrupted by PowerShell's binary-unsafe `adb exec-out` redirection ó a tooling defect, documented, and the three surviving captures were re-taken with `adb pull`.
- `scripts/compare-screens.py` on the four main pairs: **palette match 1.00 / 0.96 / 0.95 / 0.92** (the share of the desktop palette with a close Android colour); row-profile correlation honestly near zero (portrait phone vs wide window ó geometry, not colour). Composites: `parity-fresh-*.png`.

### 7.10 Honest limits of this phase

1. ~~The SRM live PCM tap is an open defect (above).~~ **Closed by phase 8** - see docs/SUZUKI_RECOGNITION.md.
2. macOS/Linux unverified; the CI workflow is prepared on current runners (macos-15/macos-26) and builds the SongRec dylib on the runner, but was never triggered from this Windows host.
3. KEXP's MP3 mount is broken server-side (502); the AAC mounts answer.
4. No real Last.fm/ListenBrainz and no real Xtream provider account were contacted.
5. The equalizer sliders, the lyrics sheet and the Statistics/Show log buttons were not click-through automated on the desktop; their backends are unit/live-verified.
6. WebDAV, MPD, proxy, external player, Android Auto/Cast/widget, xmplaylist/StellarTunerLog remain unported; the launchd/systemd halves of OS scheduling follow the contract but are not wired.

---

## 8. Recognition Mode and the Archives (2026-12-22/23)

### 8.1 The rename: Suzuki Recognition -> Recognition Mode

Every user-facing string that named the feature **Suzuki Recognition** now
says **Recognition Mode**: the settings switch (`Settings.kt`), the station
metadata editor and its notes (`App.kt`, `StationMetadataConfig`), the
player note in `DesktopBackend` and the settings search keywords. The keys
(`settings_srm_enabled`, `station_metadata_config_*`) and the mode values
(`AUTOMATIC`/`CUSTOM`/`SRM_ONLY`) did not change - saved settings survive
the rename with no migration. The Android side is renamed the same way
(`strings_srm.xml`, `strings_metadata_config.xml`).

### 8.2 The desktop PCM tap defect is fixed

The live tap reported `chunks=0` and was believed to be a libVLC
limitation. It was two real bugs, found with diagnostics added one at a
time (the full story is in `docs/SUZUKI_RECOGNITION.md`):

1. `DefaultAudioCallbackAdapter(4096)` - the constructor argument is
   **bytes per sample**; S16N mono is **2**. With 4096 the adapter asked
   JNA for `sampleCount * 4096` bytes out of a `sampleCount * 2` buffer
   and JNA threw `Invalid memory access` inside every callback, so
   `onPlay` never ran. Fixed to `2`.
2. The conversion read the byte count from vlcj's `dataSize` (which is
   the *sample count*) - half the audio - so the fingerprinter saw 8 kHz
   while being told 16 kHz. Fixed to size the conversion by `data.size`.

Diagnostics kept because they are useful: `fed=<samples>` (about 16000/s
means the geometry is right), `rms=<value>` (music reads 5000-15000; a
silent window is logged `window_silent`, not `no_match`), and
`reject=<reason>` (`no-track`, `match-count:2`, `skew:...`) - why the
catalogue's answer was not accepted.

**Live verification** (`LIVE_SRM_CHECK=1`, Radio Paradise main MP3,
2026-12-22/23): `chunks` and `fed` grow continuously; two-window
confirmation fires; two different real songs were published from real
audio, both `source=SRM/verified` with `srmClean=true` (no stream or
channel metadata ever substituted):

- `Mierador` - Foutloos
- `Sense of Purpose (Live Acoustic at London's Jacob Street Studios)` -
  Pretenders

### 8.3 The Archives: the connectors and the screen

A new **Archives** section (rail entry, `AppTab.ARCHIVES`) browses and
plays historical broadcasts through three connectors in `:core`
(`net.programmierecke.radiodroid2.archives`, shared word for word with the
Android build, same fixtures):

- **WFMU** - the show directory of wfmu.org, the per-show MP3 RSS feeds,
  `listen.m3u` resolution and the playlist pages. The playlist pages carry
  each song's start time in the "Approx. start time" column (with WFMU's
  own jump links) - those are parsed into seekable places; a song without
  a time stays un-jumpable.
- **KEXP** - `api.kexp.org`: the streaming archive endpoint (the hour's
  chunk with the offset of the hour inside it), the shows/hosts/programs
  lists and the plays with their exact airdates. The hour is asked for at
  its middle first (chunks start at :50 and the boundary answer can be
  the chunk that is ending) and the song places are counted from where the
  winning chunk begins. A response whose `sg-url` is an explicit JSON
  `null` is rejected - the JSON reader of Android turns such a null into
  the text `"null"`, which must never become an address.
- **Internet Archive** - the search of the collections and the metadata
  of one item: the stations by `identifier:(...*)`, the collections (radio
  recordings, airchecks, old time radio, the Live Music Archive), genres,
  free text search and random vintage picks. `stream_only` items are
  streamed from the archive's own servers; the app never offers a
  download of them.

The screen has: continue listening, favourite shows, the directory,
per-section filters ("Filter this list by name or date..."), a search over
the historical broadcasts, a random vintage button, the broadcast player
with its playlist (tap a song to seek), favourite toggle and remembered
listening position. The remembered broadcasts live in `archive_shows.json`
through `AppStore`.

### 8.4 Verification of the desktop archives

`LIVE_ARCHIVES_CHECK=1` walks the whole feature through the same backend
the screen calls, against the real services (2026-12-23):

```
LIVE_ARCHIVES wfmu_shows pass=true count=581 first=Wake
LIVE_ARCHIVES wfmu_episodes pass=true count=22 first=Wake with Clay Pigeon from Dec 22, 2026
LIVE_ARCHIVES wfmu_play pass=true positionMs=1112
LIVE_ARCHIVES wfmu_seek pass=true targetMs=201000 positionMs=201824 song=Until You Come Back To Me...
LIVE_ARCHIVES wfmu_resume pass=true saved=201824 resumed=201824
LIVE_ARCHIVES kexp_shows pass=true count=112 pick=The Afternoon Show
LIVE_ARCHIVES kexp_tracks pass=true count=12 first=705s P.S.
LIVE_ARCHIVES ia_browse pass=true count=25 first=KALX 90.7 FM : November 19, 2019 09:00AM-10:00AM PST error=null
LIVE_ARCHIVES ia_search pass=true count=25 first=WTWW Has Audio Issues, Snaps Out Of It...
LIVE_ARCHIVES ia_favorite pass=true savedId=internet-archive:wtww-has-audio-issues...
LIVE_ARCHIVES ia_random pass=true picked=BFBS Brize Norton : September 24, 2018 03:00AM-04:00AM BST error=null
```

The seek landed within 824 ms of the target and the replay resumed at
exactly the saved place (201824 -> 201824). The KEXP places are file
positions (705 s), never wall-clock moments - the check fails if any
offset looks like an epoch.

### 8.5 Build of this phase

```
:core:test + :composeApp:jvmTest   29 suites / 122 tests, 0 failures
                                   (28 core suites / 119 tests + 1 JVM suite / 3)
:composeApp:packagePortableZip     BUILD SUCCESSFUL
Windows portable zip               RadioDroid-1.0.0-windows-x64-portable.zip
                                   171,377,399 bytes, 2026-12-22 21:30
```

The `:core` Java sources are now compiled with an explicit UTF-8 encoding
(the archive connectors quote station answers that contain letters outside
ASCII; javac would otherwise read them with the charset of the host).

### 8.6 Honest limits of this phase

1. The desktop archives were verified headless through the backend that
   the screen calls; the Compose screens themselves were not click-through
   automated (no UI automation for the Compose tree on this host).
2. Recognition still depends on the public Shazam endpoint answering, as
   on Android; no offline matching is claimed.
3. KEXP chunks have gaps (a probe timestamp can fall between two chunks);
   the connector falls back toward the hour start and, when the archive
   itself has no chunk for the hour, refuses honestly instead of playing
   the wrong file.
4. macOS/Linux unverified (unchanged).
5. No real Last.fm/ListenBrainz accounts were contacted.


## 9. Favourite folders from what the stations say (2026-12-23)

The Folders screen gained a **Create from...** button next to New
folder: it files the favourites that are in no folder into folders
built from the genres, the country or the language of the stations.
The rules are the same plain class the Android build runs -
`core/.../station/AutoFolders.java` is a word-for-word port of
`radiodroid-modern`'s `station/AutoFolders.java` with an
attribution header - and the same nine tests run on both sides
(first tag wins, spelling variants merge, no empty folders, sorted
proposals, deterministic folder ids, reuse of an existing root folder
with the same name).

Wiring: `UiActions.createFoldersFrom(axis)` (UiModels.kt),
`DesktopBackend.createFoldersFrom` (reuses a root folder by
`AutoFolders.nameKey`, assigns only unfiled favourites, saves both
lists once), and the `Create from...` dropdown on FoldersScreen
(Genre / Location / Language).

### Verification

`
gradlew test :composeApp:compileKotlinJvm        (2026-12-23)
BUILD SUCCESSFUL in 1m 4s
core:      suites=29 tests=128 failures=0        (AutoFoldersTest 9/0)
composeApp: suites=1 tests=3 failures=0

gradlew :composeApp:packagePortableZip           (2026-12-23)
RadioDroid-1.0.0-windows-x64-portable.zip 171,388,958 bytes
`

### Incident: the overnight test run

The full `test` run started 2026-12-22 23:41 reached `:core:test`
and hung: the test worker spun for about 13 hours (45,844 s CPU) and
never finished; the completion message never arrived. The run was
killed 2026-12-23. The binary results stream showed 17 of 29 classes
finished before the hang. All 13 unfinished classes were run one by
one - every one passed - and the full rerun was green in 1m 4s. The
cause was not reproduced and is not claimed to be understood; the
state is recorded here because a claim without a result is not a
claim.

### Not claimed

* The desktop Folders screen was **not screenshotted** this session:
  driving the Compose UI with synthetic input on this live desktop did
  not work (see below), so the button was verified by compilation, the
  shared planner tests and the backend action - not by a click-through.
* The failed capture attempts are recorded honestly rather than
  replaced: the app window was covered by 16 other visible windows and
  was minimized twice during the run (the machine is in active use).
  Posted window messages reached the message loop (a posted
  WM_SYSCOMMAND minimized and restored the window), but posted and
  injected mouse messages never changed the tab in either coordinate
  space (the shell runs DPI-virtualized at 200% while the app reads
  physical pixels), and the theme draws no hover feedback to calibrate
  against. The archive-phase screenshots of the packaged app remain the
  visual evidence for the desktop build.
## Slop Edition Windows UX walkthrough

The Windows package was built with :core:test :composeApp:jvmTest :composeApp:packagePortableZip. The live walkthrough used a separate --data-dir profile. It covered favorite capture, root and child folder creation, the Move picker, drag-and-drop, reopening the folder, renaming, the deletion confirmation and auto-organization with Undo. Screenshots and remaining gaps are in the workspace at validation/slop-edition-ux/RESULTS.md.

## Consumer archives and folder verification addendum ‚Äî 2026-12-25

The final consumer pass fixed the remaining archive-playback and evidence gaps:

- Podcast feeds use the same Android-tolerant XML hardening fallback and
  media-style episode durations; episodes are not described as full broadcast
  recordings with invented playlists.
- The Archive player now exposes free seeking with a slider in addition to
  playlist-track jumps.
- The Current's real podcast enclosures traverse a long public-radio tracking
  redirect chain that libVLC rejects. `PlaybackRedirectResolver` follows the
  server-published chain once through OkHttp and passes only the resulting real
  audio address to VLC. The regression test follows seven local redirects.
- The final headless live check passed end to end:
  `LIVE_ARCHIVES_RESULT ok=true`, including KOOP 40 episodes + playback,
  WWOZ 131 episodes + playback, KVRX 88 episodes + playback, The Current 6
  episodes + playback + seek to 90,805 ms for a 90,000 ms target, WFMU
  playback/seek/resume, KEXP shows/tracks, and Internet Archive
  browse/search/favorite/random. The complete output is in the outer workspace
  at `validation/slop-edition-consumer-verification/logs/desktop-live-archives-final.txt`.
- Compose window captures verify the integrated Favorites root (folder tiles,
  counts and unfiled stations), the Archives hub, and The Current playing at
  `1:43 / 3:18` after a seek. OS-level synthetic input remained unreliable on
  this host; navigation was driven through the same backend actions the UI
  invokes, and the temporary verification driver was removed before the final
  build.

Final build: `:core:test :composeApp:jvmTest :composeApp:compileKotlinJvm
:composeApp:packagePortableZip -PexcludeLocalSecrets=true` completed
successfully. Core: 37 suites / 152 tests / 0 failures. Compose JVM: 1 suite /
3 tests / 0 failures. `RadioDroid-1.0.4-windows-x64-portable.zip` is
171,627,589 bytes.

## Desktop archive, metadata, volume and close-action defect batch ‚Äî 2026-12-28

This batch answered the desktop UX defects reported against the archives,
Radio Paradise FLAC metadata, the volume control and the window close button.
The product commits on `main` are:

- `9d91a66` ‚Äî WFMU playlist rows use the visible song cell and decode numeric
  HTML entities, instead of mixing hidden comment/favourite markup into the
  song title.
- `22eeaa8` ‚Äî the desktop metadata registry is at Android parity: 173
  connectors, including the Radio Paradise FLAC channels and their official
  now-playing endpoints.
- `60e1a05` ‚Äî archive browsing has explicit Back/All archives navigation,
  sectioned station/collection/genre entry points, filtering, Internet
  Archive year/sort controls and stale-response protection.
- `f5e618b` ‚Äî the window close button can ask every time, keep playing in the
  tray, or quit; the choice can be remembered and is also editable in
  Settings.
- `bd1d5fc` ‚Äî volume updates are coalesced off the Compose thread, the slider
  is wider and supports one-percent mouse-wheel steps, and the requested
  volume is reapplied once libVLC has a real audio output.

### Commands and results

Final build and unit verification on the committed tree:

```text
gradlew.bat :core:test :composeApp:jvmTest :composeApp:packagePortableZip --console=plain
BUILD SUCCESSFUL in 44s
core:       41 suites / 162 tests / 0 failures / 0 errors
composeApp:  3 suites /   7 tests / 0 failures / 0 errors
RadioDroid-1.0.8-windows-x64-portable.zip: 171,687,607 bytes
```

Archive end-to-end verification:

```text
LIVE_ARCHIVES_CHECK=1 gradlew.bat :composeApp:liveCheck --console=plain
LIVE_ARCHIVES wfmu_shows pass=true count=581 first=Wake error=null
LIVE_ARCHIVES wfmu_episodes pass=true count=21 first=Wake with Clay Pigeon from Dec 28, 2026
LIVE_ARCHIVES wfmu_back pass=true count=581 first=wfmu-show:WA title=The shows of WFMU
LIVE_ARCHIVES wfmu_episodes_after_back pass=true count=21 first=Wake with Clay Pigeon from Dec 28, 2026
LIVE_ARCHIVES wfmu_play pass=true positionMs=1113
LIVE_ARCHIVES wfmu_seek pass=true targetMs=168000 positionMs=168849 song=Stay
LIVE_ARCHIVES wfmu_resume pass=true saved=168849 resumed=168849
LIVE_ARCHIVES kexp_shows pass=true count=112 pick=The Afternoon Show
LIVE_ARCHIVES kexp_tracks pass=true count=17 first=667s Rudolph's Revenge
LIVE_ARCHIVES koop_episodes pass=true count=40 first=Writing on the Air error=null
LIVE_ARCHIVES koop_play pass=true picked=Writing on the Air positionMs=1077
LIVE_ARCHIVES wwoz_episodes pass=true count=131 first=New Orleans Music Show with Murf Reeves error=null
LIVE_ARCHIVES wwoz_play pass=true picked=New Orleans Music Show with Murf Reeves positionMs=1117
LIVE_ARCHIVES kvrx_episodes pass=true count=88 first=They Might Be Giants duration=1120
LIVE_ARCHIVES kvrx_play pass=true picked=They Might Be Giants positionMs=1150
LIVE_ARCHIVES current_episodes pass=true count=4 first=Erasure - Baby On The Radio Forever duration=204
LIVE_ARCHIVES current_play pass=true picked=Erasure - Baby On The Radio Forever positionMs=1119
LIVE_ARCHIVES current_seek pass=true targetMs=90000 positionMs=90805 durationMs=204281
LIVE_ARCHIVES ia_browse pass=true count=25 first=KALX 90.7 FM : November 19, 2019 09:00AM-10:00AM PST error=null
LIVE_ARCHIVES ia_search pass=true count=25 first=Qmusic (NL) - zondag 22 februari 2026
LIVE_ARCHIVES ia_favorite pass=true savedId=internet-archive:nl-radio_qmusic_20260222_w1npqcnvv1
LIVE_ARCHIVES ia_random pass=true picked=KSUN 1400 AM/K293CO 106.5 FM [La Mejor 106.5 FM / 1400 AM] : November 18, 2026 06:00AM-09:00AM MST error=null
LIVE_ARCHIVES_RESULT ok=true
BUILD SUCCESSFUL in 1m 37s
```

The `wfmu_back` and `wfmu_episodes_after_back` lines are new in this batch:
the harness drills into a WFMU show, returns to the 581-row show directory,
and opens the same show again. `song=Stay` is live evidence that the WFMU
playlist parser exposes a real song title rather than hidden markup.

Radio Paradise Rock FLAC live metadata verification:

```text
LIVE_DURATION_SECONDS=35
LIVE_STATION_URL=https://stream.radioparadise.com/rock-flac
LIVE_CAPTURE_SCROBBLE=0
LIVE_BACKUP_CHECK=0
gradlew.bat :composeApp:liveCheck --console=plain

LIVE_CHECK scrobbleRadioConnectors=173
LIVE_CHECK t=1s state=Playing title='It Ain't Over' artist='The Black Keys' source=DISCOVERY/recent artwork=true
LIVE_CHECK final state=Playing title='It Ain't Over' artist='The Black Keys' album='Dropout Boogie' source=DISCOVERY/recent rule=explicit_artist
LIVE_CHECK discovery=[connector=radioparadise-rock fetched='The Black Keys - It Ain't Over']
LIVE_CHECK_RESULT ok=true playingObserved=true metadataObserved=true artworkObserved=true duration=35s
BUILD SUCCESSFUL in 50s
```

The archive catalog unit test fixes the intended breadth at 11 station
entries, 4 Internet Archive collections and 14 genre entry points ‚Äî the same
catalog carried by the ported Android `ArchiveDirectory`. The close-action
storage test covers persistence of `minimize`, acceptance of `quit`, and the
fallback of an unknown value to `ask`. The volume dispatcher test covers the
immediate first write, the guaranteed newest trailing write and clamping to
0‚Äì100.

### Honest limits

1. The Compose close dialog and volume slider were compile-verified and their
   storage/worker logic was unit-tested, but they were not click-through
   automated on this host. No manual audible measurement of volume latency is
   claimed; the latency fix is code-level evidence (the UI thread no longer
   waits on libVLC, and startup volume is reapplied after the audio output
   exists).
2. The archive playback/navigation checks are headless checks through the
   same backend actions the Compose controls invoke; the Compose tree itself
   was not driven by synthetic mouse input.
3. macOS and Linux remain unverified in this batch.
