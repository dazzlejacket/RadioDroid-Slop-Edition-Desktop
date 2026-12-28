## RadioDroid Desktop 1.0.6

### Highlights
- **ListenBrainz sign-in & scrobbling**: Increased HTTP timeouts for slow TLS handshakes, fixed token validation parsing, stripped any accidental `Token ` prefix, auto-filled the resolved username, and surfaced specific error messages.
- **Metadata cleanup**: Stripped surrounding quotes and trailing `on <Show> on <Station>` / `on <Station>` suffixes (e.g. WFMU) so track titles, artists, album artwork lookups, and scrobbles stay clean.
- **UI cleanup**:
  - Removed the redundant status notification pill from the top bar.
  - Replaced `Sort: Default` with toggleable `Bitrate ↓`, `Bitrate ↑`, `Codec`, and `A–Z` chips.
  - Removed the redundant `Top categories` bulk-import button from Import Stations.

### Downloads
- **Windows (x64)**: `RadioDroid-1.0.6-windows-x64-setup.exe` (installer) or `RadioDroid-1.0.6-windows-x64-portable.zip` (portable)
- **macOS (Apple Silicon)**: `RadioDroid-1.0.6-macos-arm64.dmg`
- **macOS (Intel)**: `RadioDroid-1.0.6-macos-x64.dmg`
- Checksums are included in `SHA256SUMS-*.txt`.
