# Reuse and adaptation map

RadioDroid Desktop deliberately ports the plain-Java logic of
`radiodroid-modern/` instead of recreating it. The ported files keep their
origin header and are compiled into the `:core` Java 17 module; the desktop UI
and native/OS glue live in `:composeApp` (Kotlin Multiplatform `commonMain` +
JVM `jvmMain`).

## Reused with little or no logic change (plain Java in `:core`)

| RadioDroid area | Ported files | Use in the desktop app |
|---|---|---|
| Metadata normalization | `TrackMetadataNormalizer`, `TrackEventTracker`, `NormalizedTrackMetadata`, `TrackMetadata`, `MetadataSource`, `TrackFreshness`, `NormalizationConfidence`, `TrackTitleSplitter`, `ExplicitArtist`, `ScrobbleTextCleaner`, `SongIdentity`, `StationArtistIdentity`, `AlbumMatch`, `ConcertInfo` | One metadata decision path (`MetadataPipeline`) for ICY/stream, ID3 and custom metadata. Ambiguous/unsplit titles are not guessed; same station/title/artist with a changed non-zero event stamp is a new event; scrobble title cleaning is the upstream rule. |
| Stream metadata parsing | `IcyMetadataParser`, `StructuredMetadataParser` (and ported `Id3MetadataParser` API with desktop ID3v2 frame decoding in `:core`) | Reads ICY `StreamTitle`/`StreamUrl` and ID3v2 text/comment frames. |
| Custom metadata | `StationMetadataConfig`, `CustomMetadataParser`, `CustomMetadataFreshness`, `CustomMetadataClient` | JSON/XML/TEXT field mapping, regex/text modes, timestamp parsing, 256 KiB bound, DOCTYPE/XXE protections and freshness classification. |
| Radio Browser directory | `DirectoryAccess`, `MirrorCircuit`, `RequestGate` | Mirror failover, per-mirror circuit pause, request gate and last-answer fallback; wrapped by desktop `RadioBrowserClient` that parses station JSON. |
| Reconnect policy | `ReconnectController`, `RetryPolicy` | The single owner of retry/reconnect decisions and backoff; the backend routes VLC failures/progress through it. |
| Last.fm | `LfmApiClient`, `LfmScrobblePolicy`, `LfmMetadataSearcher` | `getMobileSession`, `updateNowPlaying`, `scrobble`, signature generation; listening-time/once-per-broadcast policy and artwork search. |
| ListenBrainz | `ListenBrainzApiClient`, `ListenBrainzSettings` | Token validation, `playing_now` and `single` listen payloads and accepted/error parsing. |

## Ported with desktop adaptation

| Ported file | Adaptation |
|---|---|
| Android annotation imports (`androidx.annotation`) | Replaced with JetBrains annotations (`org.jetbrains.annotations`) in the ported files. |
| `BuildConfig` | Small desktop replacement (`VERSION_NAME`, `DEBUG`) because there is no Android build config. |
| `StationMetadataConfig` | Android `SharedPreferences` load/save moved to the desktop `AppStore`; the value object and validation rules stay. |
| `ListenBrainzApiClient` / `LfmApiClient` | Optional base URL constructor/override added for the local capture harness; production endpoints are the same HTTPS APIs. |
| `TrackMetadataSearcher` / `Id3MetadataParser` | Desktop-network / desktop ID3 frame decoding where the Android implementation relied on Android classes. |
| `DirectoryAccess` glue | `RadioBrowserClient` provides the HTTP transport and JSON station parsing; `DirectoryAccess` still makes the mirror/circuit decisions. |

## Desktop-native glue (not from Android)

These are new code because they replace Android framework services; the
decision rules above are still the ported classes.

- `:core` desktop core:
  - `DesktopBuildConfig` — build-time Last.fm resource, runtime overrides and
    per-OS data directory.
  - `DesktopStation`, `DesktopSettings`, `HistoryEntry`, `ScrobbleRecord` —
    desktop data models; `AppStore` persists JSON files for settings,
    favourites, history, scrobbles and per-station metadata configs.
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
  - `App.kt` — Material 3 Compose UI (Browse, Favourites, History, Settings,
    now-playing bar, dialogs, metadata editor, auth forms, scrobble log).
  - `UiModels.kt`, `Artwork.kt`, `Platform.kt` — UI state/actions and small
    platform expectations.
- `:composeApp` `jvmMain`:
  - `VlcAudioPlayer.kt` — VLCJ/libVLC playback, bundled VLC discovery, event
    callbacks, observed media-state reconciliation and audio diagnostics.
  - `DesktopBackend.kt` — implements `UiActions`, owns the `StateFlow<UiState>`,
    wires playback/metadata/artwork/scrobble/reconnect/persistence/vault.
  - `CredentialVault.kt` — Windows DPAPI (current-user) vault; owner-only file
    fallback on other platforms.
  - `Artwork.jvm.kt`, `Platform.jvm.kt` — Skia image decoding and Java time
    formatting.
  - `Main.kt` — Compose Desktop window entry point.
  - `LiveCheck.kt` — headless live-verification harness (not used in product UI).

## What was intentionally not reused or not done

- No Android components, `PlayerService`, ExoPlayer, Android UI or preferences
  are imported. The Android application and RadioVentana are untouched.
- The Android metadata discovery package was not copied (it depended on
  parsers outside the ported set); custom metadata, ICY, ID3 and Last.fm /
  MusicBrainz search cover the desktop prototype.
- `SRM_ONLY` (Suzuki recognition metadata mode) is not available on desktop.
  Saving it is accepted, but the app shows a note and falls back to stream
  metadata rather than pretending to recognise songs.
- No destructive database migration/fallback exists: desktop storage is its own
  JSON file store and does not touch Android data.
