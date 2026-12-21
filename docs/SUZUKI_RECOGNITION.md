# Suzuki / SongRec recognition on desktop — decision and feasibility note

**Status (2026-12-20):** Suzuki Recognition is **not implemented** on desktop.
`SRM_ONLY` is now **disabled** rather than falling back to stream metadata:

- Saving `SRM_ONLY` in the per-station metadata editor is rejected with the
  note: "Suzuki Recognition (SRM_ONLY) is not available on desktop. No stream or
  channel metadata is used for this station."
- An existing/imported `SRM_ONLY` config still plays audio through libVLC, but
  the backend starts **no** ICY/ID3 reader, **no** custom endpoint poller and
  **no** ScrobbleRadio discovery poller; VLC's title fallback is skipped, the
  now-playing title stays the station name, channel/stream fields are cleared,
  and no history or scrobble record is created.
- A live check (`LIVE_SRM_CHECK=1`, `validation/livecheck-srm.txt`) played Radio
  Paradise for 25 s with an imported SRM_ONLY config: `srmClean=true`,
  `history=0`, `scrobbleRecords=0`, audio input bytes grew, and the editor
  rejected SRM_ONLY. Unit tests cover the mode policy.

## What is already in the workspace

- The Android RadioDroid SRM mode depends on Android-specific capture/service
  plumbing and is not part of the ported desktop set.
- A sibling Rust fingerprinting library exists at
  `C:\Users\grego\Documents\Codex Projects\Chocolate Egg Cream\mobile\android\native\songrecfp`
  (based on SongRec / Shazam-style fingerprinting: `chfft`, `rubato`,
  `byteorder`, `base64`, `crc32fast`, GPL-3.0+). It is not built or wired into
  this desktop project.

## What portable desktop recognition would require

1. **Audio capture of what is playing** without a microphone privacy surprise.
   - Windows: WASAPI loopback or a virtual audio cable; or tap decoded PCM
     through VLCJ audio callbacks without disturbing playback.
   - macOS: ScreenCaptureKit/CoreAudio loopback needs system permissions or a
     virtual device; a decoded-PCM tap inside the player is cleaner.
   - Linux: PipeWire/PulseAudio monitor source or the same decoded-PCM tap.
2. **Fingerprinting and matching** by reusing the Rust `songrecfp` crate
   (standalone helper or JNI/JNA) instead of rewriting DSP. Matching against a
   third-party public endpoint raises terms-of-service, rate-limit and
   licensing questions; offline matching needs a licensed fingerprint database.
3. **Confirmation and metadata hygiene**: require repeated/stable confirmation,
   label recognition as a separate source, never overwrite confirmed stream
   metadata with an unconfirmed guess, and scrobble only once per confirmed
   track through the existing `TrackEventTracker`/`LfmScrobblePolicy`.
4. **Packaging and licensing**: SongRec-derived code is GPL-3.0+; ship it as an
   optional separate helper with source/licence notices, disabled by default.

## Recommendation

Keep recognition as a separate, optional module after the radio core. The
desktop app must not pretend to recognise songs or silently substitute channel
metadata for `SRM_ONLY`. When recognition is implemented, it should emit a
separate confirmed source and keep the single-metadata-path and scrobble rules.
