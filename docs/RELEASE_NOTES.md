## RadioDroid Desktop 1.0.5

### Highlights
- **Windows installer (`.exe`)**: Added an installable `RadioDroid-1.0.5-windows-x64-setup.exe` with bundled libVLC, Start Menu and Desktop shortcuts, and clean uninstall, alongside the portable `.zip`.
- **Last.fm sign-in & scrobbling fix**: Fixed `auth.getMobileSession`, `track.updateNowPlaying`, and `track.scrobble` to use HTTP `POST` form bodies and exclude `format`/`callback` from the `api_sig` signature per the Last.fm API specification.
- **Archives & podcasts**: Added desktop archive providers and made podcast archive playback seekable.
- **UI polish**: Simplified stream quality labels, kept filed favorites out of the root list, and cleaned up internal labels on Windows screens.

### Downloads
- **Windows (x64)**: `RadioDroid-1.0.5-windows-x64-setup.exe` (installer) or `RadioDroid-1.0.5-windows-x64-portable.zip` (portable)
- **macOS (Apple Silicon)**: `RadioDroid-1.0.5-macos-arm64.dmg`
- **macOS (Intel)**: `RadioDroid-1.0.5-macos-x64.dmg`
- Checksums are included in `SHA256SUMS-*.txt`.
