# Suzuki / SongRec recognition on desktop — implemented core, open PCM tap

**Status (2026-12-22): the engine, provider, confirmation and publication
pipeline are implemented and unit-verified; the live PCM tap is an open
defect on this host (libVLC never delivers decoded audio to the callbacks),
so no live on-air recognition is claimed.**

SRM_ONLY (Recognition Only) is no longer a disabled mode. The desktop runs
Android's recognition pipeline with the same rules:

- **Engine**: the vendored SongRec fingerprint crate
  (`vendor/srm-songrecfp`, GPL-3.0+, shared byte-for-byte with the Android
  build) now has a plain C ABI (`src/capi.rs`) beside the Android JNI
  binding. `cargo build --release` on this host produces
  `songrecfp.dll` (x86_64-pc-windows-msvc, 223,744 bytes,
  SHA-256 `C81A4B16514AEC8858CA160ED1DFACC4D8711472F1C64279AC7DB50D2F262B01`),
  bundled as the core resource `srm/songrecfp.dll` and extracted read-only
  before loading — the same packaging idea as the Android asset. The macOS
  CI workflow builds `libsongrecfp.dylib` for aarch64 on the runner.
- **Audio tap**: a second, silent libVLC media player whose audio output is
  an `S16N`/16 kHz/mono callback feeds a bounded 12-second window tap
  (`SrmPcmTap`). The microphone is never used; recognition samples the
  decoded stream itself.
- **Provider**: `SrmProvider` posts the fingerprint to the Shazam discovery
  endpoint with Android's exact request, headers, 512 KiB bound and
  Retry-After handling, and accepts only a single match with a valid offset,
  timeskew and frequencyskew.
- **Confirmation**: `SrmConfirmation` requires two non-overlapping windows
  at least 8 seconds apart whose track id, artist and title agree and whose
  offset advanced by the elapsed time (±10 s). A first match is a candidate,
  never a publication.
- **Publication**: a twice-confirmed track flows through the one metadata
  pipeline with source SRM and freshness VERIFIED, feeding the display, the
  history and the scrobblers like a confirmed stream title, with the
  "Audio verified · 2 independent matches" note. Nothing is published while
  the listener sits behind live in a rewind snapshot.
- **Mode policy**: the editor offers SRM_ONLY exactly when the engine is
  available; without it the old honest refusal stands and stream/channel
  metadata is still never substituted. A settings switch (off by default,
  as on Android) gates the fingerprint requests.

## Verification and its honest limits

- `SrmConfirmationTest` ports Android's two-window confirmation tests and
  adds provider validation and tap-window rules; the bundled engine
  fingerprints a synthetic 12-second window deterministically on this host.
- The SRM live check runs the invariants on air: the listener starts and
  plays the stream, no stream/channel metadata is published for the station,
  the editor behaviour follows engine availability — and the diagnostic
  carries the honest bad news: `listener=amem=true chunks=0 PLAYING`.
  **libVLC 3.0.24 accepts the amem audio output, plays the media, and never
  calls the audio callbacks on this host.** Three wirings were tried —
  shared factory with `setOutput("amem")`, a dedicated `MediaPlayerFactory`
  with `--aout=amem`, and a per-media `:aout=amem` option — all with the
  same result. Until that is solved (a likely path is feeding the
  fingerprinter from the on-disk time-shift spool instead of a libVLC
  callback), SRM_ONLY stations stay metadata-clean, nothing is faked, and no
  recognition is claimed.
- Recognition would also depend on a third-party public endpoint answering,
  exactly as the Android feature does; no offline matching is claimed.
