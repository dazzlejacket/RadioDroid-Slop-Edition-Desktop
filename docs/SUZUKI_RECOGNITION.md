# Suzuki / SongRec recognition on desktop — feasibility note

**Status:** separate investigation only. Nothing in this prototype claims to
recognise songs, and `SRM_ONLY` is explicitly reported as unavailable on
desktop with a fallback to stream metadata.

## What is already in the workspace

- `RADIODROID_DEC2026_RECOGNITION_PLAN.md` describes the Android research plan
  and confirmation rules for a recognition feature.
- A sibling Rust fingerprinting library exists at
  `C:\Users\grego\Documents\Codex Projects\Chocolate Egg Cream\mobile\android\native\songrecfp`
  (based on SongRec / Shazam-style fingerprinting: `chfft`, `rubato`,
  `byteorder`, `base64`, `crc32fast`, GPL-3.0+). It exposes a `cdylib` for JNI
  and includes an example `fingerprint.rs`; it is not built or wired into this
  desktop project.
- The Android RadioDroid code has an SRM metadata mode, but it depends on
  Android-specific capture/service plumbing and is not part of the ported set.

## What desktop recognition would require

1. **Audio capture of what is playing**
   - Windows: WASAPI loopback capture (or a virtual audio cable) to get PCM
     samples of the stream output without a microphone. A microphone path
     raises privacy/permission questions and should be opt-in.
   - macOS: ScreenCaptureKit/CoreAudio loopback needs a system extension or
     virtual device; Linux: PipeWire/PulseAudio monitor source.
   - Alternative that avoids loopback: tap the decoded PCM inside the player.
     VLCJ can provide audio callbacks/`AudioFormat` callbacks, but adding a
     per-sample tap must not disturb playback; it should be tested as a
     separate module. A separate capture path is cleaner for a prototype.
2. **Fingerprinting and matching**
   - The Rust `songrecfp` crate computes fingerprints and signatures. Reuse it
     as a standalone process or a JNI/JNA library instead of rewriting the DSP.
   - Matching against the public Shazam endpoint used by SongRec depends on a
     third-party service and its terms; it is not an official RadioDroid
     feature and must be opt-in, rate-limited and attributed. Bundling a
     proprietary endpoint or keys would need a licensing/ToS review.
   - Offline-only fingerprint matching would need a licensed fingerprint
     database; that is out of scope for this prototype.
3. **Confirmation and metadata hygiene**
   - Do not overwrite ICY metadata with an unconfirmed guess. Follow the
     December 2026 plan: require repeated/stable confirmation, show
     "recognised" as a separate source and keep stream metadata as the primary
     source when available.
   - Scrobbling must only happen once per confirmed track; reuse
     `TrackEventTracker`/`LfmScrobblePolicy` as the single decision path.
4. **Packaging and licensing**
   - SongRec-derived code is GPL-3.0+ and can be shipped as a separate helper
     executable with its licence/source notice, or linked into this GPL-3.0
     desktop project.
   - Keep it optional and off by default so the core radio app remains simple
     and reliable.

## Recommendation

Treat recognition as a **separate, optional module** after the radio core is
stable. First build a Windows-only WASAPI-loopback prototype that feeds the
existing `songrecfp` example to local fingerprints/logs, measure accuracy and
resource use over real stations, and only then wire a confirmed result into
the UI as an alternative metadata source. Do not block or fake recognition in
the current player.
