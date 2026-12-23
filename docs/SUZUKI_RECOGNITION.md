# Recognition on desktop — the tap is fixed, real songs are recognized

**Status (2026-12-23): the audio tap works, and the desktop recognizes
real songs from the real stream of a station. Verified with the live
harness against Radio Paradise: two different songs were confirmed through
the two-window rule and published as `SRM/verified`, with no stream or
channel metadata ever substituted.**

SRM_ONLY (Recognition Only) runs Android's recognition pipeline with the
same rules:

- **Engine**: the vendored SongRec fingerprint crate
  (`vendor/srm-songrecfp`, GPL-3.0+, shared byte-for-byte with the Android
  build) has a plain C ABI (`src/capi.rs`) beside the Android JNI
  binding. `cargo build --release` on this host produces
  `songrecfp.dll` (x86_64-pc-windows-msvc), bundled as the core resource
  `srm/songrecfp.dll` and extracted read-only before loading — the same
  packaging idea as the Android asset. The macOS CI workflow builds
  `libsongrecfp.dylib` for aarch64 on the runner.
- **Audio tap**: a second, silent libVLC media player whose audio output
  is an `S16N`/16 kHz/mono callback feeds a bounded 12-second window tap
  (`SrmPcmTap`). The microphone is never used; recognition samples the
  decoded stream itself.
- **Provider**: `SrmProvider` posts the fingerprint to the Shazam discovery
  endpoint with Android's exact request, headers, 512 KiB bound and
  Retry-After handling, and accepts only a single match with a valid offset,
  timeskew and frequencyskew. Why an answer was not accepted is recorded
  (`lastReject`: `no-track`, `match-count:2`, `skew:…`), so a signature the
  catalogue does not know can be told from one the service rejects.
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

## The defect that was open, and what it was

The tap reported `chunks=0` for months and was believed to be a libVLC
limitation ("libVLC never delivers PCM to the audio callbacks on this
host"). It was not. Two real bugs stood behind it, found with diagnostics
that were added one at a time:

1. **The block size of the vlcj adapter was wrong.**
   `DefaultAudioCallbackAdapter(4096)` was constructed with a *block size
   in bytes per sample* — for `S16N` mono that is **2**. With 4096 the
   adapter asked JNA for `sampleCount × 4096` bytes out of a
   `sampleCount × 2` buffer, JNA threw `Invalid memory access` on every
   chunk, and `onPlay` never ran. The callbacks had been firing all
   along; the adapter died inside them. Fixed to `DefaultAudioCallbackAdapter(2)`.

2. **The sample count was read from the wrong field.** vlcj's `onPlay`
   reports the *sample count* in `dataSize`; the byte length of the buffer
   is `data.size`. The conversion read `dataSize / 2` samples — half of
   the audio — so the fingerprinter saw 16 kHz audio decimated to 8 kHz
   while being told 16 kHz. Every fingerprint was garbage and the
   catalogue answered `no-track`. Fixed to size the conversion by
   `data.size`.

The diagnostics that made the two visible, kept because they are useful:

- `fed=<samples>` — total samples the callback delivered; ≈16000/s means
  the geometry is right (8000/s exposed bug 2).
- `rms=<value>` — power of the window; a healthy music window reads
  5000–15000 (a silent tap would read near 0 and the log says
  `window_silent` instead of `no_match`).
- `reject=<reason>` — why the provider did not accept the answer.

## Verification and its honest limits

- `SrmConfirmationTest` ports Android's two-window confirmation tests and
  adds provider validation and tap-window rules; the bundled engine
  fingerprints a synthetic 12-second window deterministically on this host.
- The live check (`LIVE_SRM_CHECK=1`, Radio Paradise main MP3) run on
  2026-12-22/23: `chunks` and `fed` grow continuously, windows confirm,
  and two different real songs were published from real audio:
  - `Mierador` — Foutloos (`source=SRM/verified`, history entry with
    `rule=explicit_artist`),
  - `Sense of Purpose (Live Acoustic at London's Jacob Street Studios)` —
    Pretenders (`source=SRM/verified`).
  Invariants held throughout: `srmClean=true` — no stream or channel
  metadata was ever published for the station, and every history entry
  carried `source=SRM`.
- Windows that the catalogue does not answer with exactly one match are
  rejected honestly (`match-count:2`, `no-track`) and never published.
- Recognition still depends on a third-party public endpoint answering,
  exactly as the Android feature does; no offline matching is claimed.
- The user-facing name of the feature is **Recognition Mode** everywhere
  since this phase (the settings switch, the station editor and the
  notes); the keys (`settings_srm_enabled`, `station_metadata_config_*`)
  did not change, so saved settings survive the rename.
