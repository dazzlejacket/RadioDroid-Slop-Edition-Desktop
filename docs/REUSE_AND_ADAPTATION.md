# Reuse and adaptation map

RadioDroid Desktop deliberately ports the plain-Java logic of
`radiodroid-modern/` instead of recreating it. The ported files keep their
origin header and are compiled into the `:core` Java 17 module; the desktop UI
and native/OS glue live in `:composeApp` (Kotlin Multiplatform `commonMain` +
JVM `jvmMain`).

## Reused with little or no logic change (plain Java in `:core`)

| RadioDroid area | Ported files | Use in the desktop app |
|---|---|---|
| Metadata normalization | `TrackMetadataNormalizer`, `TrackEventTracker`, `NormalizedTrackMetadata`, `TrackMetadata`, `MetadataSource`, `TrackFreshness`, `NormalizationConfidence`, `TrackTitleSplitter`, `ExplicitArtist`, `ScrobbleTextCleaner`, `SongIdentity`, `StationArtistIdentity`, `AlbumMatch`, `ConcertInfo` | One metadata decision path (`MetadataPipeline`) for ICY/stream, ID3, ScrobbleRadio discovery and custom metadata. Ambiguous/unsplit titles are not guessed; same station/title/artist with a changed non-zero event stamp is a new event; scrobble title cleaning is the upstream rule. |
| Stream metadata parsing | `IcyMetadataParser`, `StructuredMetadataParser` (and ported `Id3MetadataParser` API with desktop ID3v2 frame decoding in `:core`) | Reads ICY `StreamTitle`/`StreamUrl` and ID3v2 text/comment frames. |
| Custom metadata | `StationMetadataConfig`, `CustomMetadataParser`, `CustomMetadataFreshness`, `CustomMetadataClient` | JSON/XML/TEXT field mapping, regex/text modes, timestamp parsing, 256 KiB bound, DOCTYPE/XXE protections and freshness classification. |
| ScrobbleRadio / discovery connectors | `DiscoveryParsers`, `JsonPathStationParser`, `SpinitronParser`, `NprComposerParser`, `NprCadenceParser`, `PlatformStatusParser`, `ShoutcastStatusParser`, `ShoutcastJsonParser`, `IcecastStatusParser`, `InstantAudioSource`, `SecureNetPlaylistParser`, `MetadataXml`, `DiscoveryRegistry`, `DiscoverySecurity`, `StationFacts`, `DiscoveryTrack` (adapted), plus bundled `metadata_sources.json` (119 connectors) | Exact stream URL or unambiguous homepage-host matching; JSON-path mappings, connector filter words, Spinitron/NPR/KEXP/WHSN/etc. response parsers, freshness and audio-identity checks. No station-name heuristics. |
| Radio Browser directory | `DirectoryAccess`, `MirrorCircuit`, `RequestGate` | Mirror failover, per-mirror circuit pause, request gate and last-answer fallback; wrapped by desktop `RadioBrowserClient` that parses station JSON. |
| Reconnect policy | `ReconnectController`, `RetryPolicy` | The single owner of retry/reconnect decisions and backoff; the backend routes VLC failures/progress through it. |
| Last.fm | `LfmApiClient`, `LfmScrobblePolicy`, `LfmMetadataSearcher` | `getMobileSession`, `updateNowPlaying`, `scrobble`, signature generation; listening-time/once-per-broadcast policy and artwork search. |
| ListenBrainz | `ListenBrainzApiClient`, `ListenBrainzSettings` | Token validation, `playing_now` and `single` listen payloads and accepted/error parsing. |

## Ported with desktop adaptation

| Ported file / area | Adaptation |
|---|---|
| Android annotation imports (`androidx.annotation`) | Replaced with JetBrains annotations (`org.jetbrains.annotations`) in the ported files. |
| `BuildConfig` | Small desktop replacement (`VERSION_NAME`, `DEBUG`) because there is no Android build config. |
| `StationMetadataConfig` | Android `SharedPreferences` load/save moved to the desktop `AppStore` and portable backup interchange; desktop policy methods expose `usesStreamMetadata()`, `usesCustomEndpoint()`, `isRecognitionOnly()`, `desktopAvailable()` and the SRM_ONLY disabled note. |
| `LfmApiClient` / `ListenBrainzApiClient` | Optional base URL constructor/override added for the local capture harness; production endpoints are the same HTTPS APIs. |
| `TrackMetadataSearcher` / `Id3MetadataParser` | Desktop-network / desktop ID3 frame decoding where the Android implementation relied on Android classes. |
| `DirectoryAccess` glue | `RadioBrowserClient` provides the HTTP transport and JSON station parsing; `DirectoryAccess` still makes the mirror/circuit decisions. |
| Discovery parser set | Only the pure parser/registry/security classes were copied (no Android services, site scraping or Play/notification plumbing). `DiscoveryTrack` is reduced to the fields the parsers produce and uses the same timestamp/lease freshness rule. `ScrobbleRadioService` provides bounded HTTPS fetch (POST `{}` for NPR Cadence) and rejects records requiring audio identity or stale records. |
| `PortableBackupInterchange` | New plain-Java desktop implementation of Android's `radiodroid-portable-backup` v1 schema (zip + `backup.json`), Android `DataRadioStation`, `StationEntity`, `TrackHistoryEntry` and `SettingsBackupHelper` typed-entry shapes; no credentials export and no decryption of Android encrypted credentials. |

## Desktop-native glue (not from Android)

These are new code because they replace Android framework services; the
decision rules above are still the ported classes.

- `:core` desktop core:
  - `DesktopBuildConfig` — build-time Last.fm resource, runtime overrides and
    per-OS data directory.
  - `DesktopStation`, `DesktopSettings`, `HistoryEntry`, `ScrobbleRecord` —
    desktop data models; `AppStore` persists JSON files for settings,
    favourites, history, scrobbles and per-station metadata configs.
  - `PortableBackupInterchange` — Android-compatible portable backup export and
    import (`.rdbackup`, raw `backup.json` or settings-only JSON); bounded zip
    reading, stable de-duplication, no sensitive settings export.
  - `ScrobbleRadioService` — bundled catalogue matching and bounded connector
    transport around the ported parsers.
  - `RadioBrowserClient` — OkHttp transport for Radio Browser over the ported
    `DirectoryAccess` decision layer.
  - `IcyMetadataReader` — second HTTP request with `Icy-MetaData: 1` and no
    total call timeout; feeds `IcyMetadataParser` and can read a bounded initial
    ID3v2 tag when there is no in-band ICY.
  - `CustomMetadataService` — bounded HTTP fetch around `CustomMetadataParser`
    and `CustomMetadataFreshness`.
  - `ArtworkService` — hashed file cache with size/content guards; URLs are not
    logged.
  - `MetadataPipeline`, `ScrobbleEngine` — one metadata path and one scrobble
    coordinator connecting the ported normalizer/tracker/policies/clients to
    the desktop app asynchronously.
- `:composeApp` `commonMain` UI:
  - `App.kt` — Material 3 Slop Edition UI (Browse, Favourites, History,
    Settings, now-playing bar, dialogs, metadata editor, auth forms, scrobble
    log, Android migration card).
  - `MiniPlayer.kt` — compact always-on-top mini-player content using the same
    Material 3 colour scheme and artwork tile.
  - `UiModels.kt`, `Artwork.kt`, `Platform.kt` — UI state/actions and small
    platform expectations.
- `:composeApp` `jvmMain`:
  - `VlcAudioPlayer.kt` — VLCJ/libVLC playback, bundled VLC discovery for
    Windows/macOS/Linux layouts, event callbacks, observed media-state
    reconciliation and audio diagnostics.
  - `DesktopBackend.kt` — implements `UiActions`, owns the `StateFlow<UiState>`,
    wires playback/metadata/discovery/artwork/scrobble/reconnect/persistence/
    vault and backup import/export.
  - `CredentialVault.kt` — DPAPI (Windows), Keychain via `/usr/bin/security`
    (macOS), Secret Service via `secret-tool` (Linux), single JSON blob and
    in-memory cache, owner-only POSIX 600 fallback.
  - `MediaKeyBridge.kt` — Windows global media keys through `RegisterHotKey`;
    window-focused media keys for other platforms.
  - `Artwork.jvm.kt`, `Platform.jvm.kt` — Skia image decoding and Java time
    formatting.
  - `Main.kt` — Compose Desktop application, menu bar, tray/menu-bar icon,
    mini-player window and key handling.
  - `LiveCheck.kt` — headless live-verification harness (not used in product UI).

## What was intentionally not reused or not done

- No Android components, `PlayerService`, ExoPlayer, Android UI or preferences
  are imported. The Android application and RadioVentana are untouched.
- The Android `MetadataSourceResolver` site-scraping search and `MetadataDiscovery`
  worker are not copied; desktop uses the bundled exact-match ScrobbleRadio
  connectors, ICY/ID3 and per-station CUSTOM endpoints.
- `SRM_ONLY` (Suzuki recognition metadata mode) is **disabled** in this build.
  Saving it is rejected, an existing imported config shows the disabled note,
  and no stream/channel metadata is substituted for it. See
  `docs/SUZUKI_RECOGNITION.md`.
- No destructive database migration/fallback exists: desktop storage is its own
  JSON file store and does not touch Android data.
- macOS `.app`/`.dmg` packaging is configured and wired into CI, but was not
  built or run on this Windows host. Linux packaging uses the same code path
  and was not run here either.
