## RadioDroid Desktop 1.0.9

### Highlights
- **Pick Any Song in Radio & Concert Archives**:
  - Multi-track Internet Archive items (including Live Music Archive `etree` concerts) now expose their full ordered tracklist with durations — click any song to play it directly, with automatic track advance, Now Playing updates, and scrobbling.
  - Clicking a timestamped song in WFMU/KEXP/KOOP archive playlists now immediately updates position and resumes playback even if paused.
  - Timestamped archive playlists now feed the scrobble engine with distinct per-track broadcast keys; KEXP in-progress slots are clearly marked rather than pretending to be completed recordings; random Internet Archive discovery skips unusable entries.
- **WFMU Authoritative Metadata, Ten Club Parsing & Per-Station Scrobble Opt-Out**:
  - Uses WFMU's structured now-playing feed as the authoritative source (keeping song, programme, and host speech separate).
  - Conservative Ten Club trailing-artist metadata parsing and a per-station **Scrobble this station** opt-out toggle persisted across portable backups.
- **Playback Reliability & UI Cohesion**:
  - Serialized libVLC calls off the Compose UI thread so archive pause/seek and live station clicks stay responsive.
  - Real byte/output-based silent-stream stall detection, startup timeout recovery, output-gated scrobble clock, bounded artwork cache, compact quality dropdowns, and narrow-window icon navigation rail.

### Downloads
- **Windows (x64)**: `RadioDroid-1.0.9-windows-x64-setup.exe` (installer) or `RadioDroid-1.0.9-windows-x64-portable.zip` (portable)
- **macOS (Apple Silicon)**: `RadioDroid-1.0.9-macos-arm64.dmg`
- **macOS (Intel)**: `RadioDroid-1.0.9-macos-x64.dmg`
- Checksums are included in `SHA256SUMS-*.txt`.
