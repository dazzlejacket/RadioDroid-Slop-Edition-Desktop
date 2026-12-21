# Platform feasibility: Windows, macOS and Linux

## What is built and verified

Built and verified on this Windows 11 machine:

- Compose Desktop JVM application image (`:composeApp:createDistributable`)
- Windows x64 portable zip with bundled libVLC 3.0.24 runtime
  (`:composeApp:packagePortableZip`)
- Extracted the portable zip to a temporary folder and launched
  `RadioDroid.exe` from there with a non-image working directory; the window
  opened (4.5 s) and the process loaded `libvlc.dll` / `libvlccore.dll` from
  the extracted package's `vlc/` folder (not from the system VLC install).
  Real audio, metadata, reconnect and directory traffic were exercised with
  the `LiveCheck` harness against that bundled runtime (`validation/RESULTS.md`
  § 2.2).

Not verified on macOS or Linux (no such hosts in this workspace). No claim of
device/OS verification is made for them.

## Why the prototype is portable

- The UI is Kotlin Multiplatform in `commonMain`, using only Compose
  runtime/foundation/material3/ui/resources and coroutines. The only platform
  expectations are `rememberImageFromFile` (Skia on JVM) and
  `formatTimestamp` (Java time on JVM).
- The reusable logic in `:core` is plain Java 17 with no Android imports and
  only portable dependencies (OkHttp, org.json, JetBrains annotations).
- `VlcAudioPlayer` is JVM code using VLCJ; libVLC itself exists on Windows,
  macOS and Linux. `findBundledVlc()` already looks for `libvlc.dll`,
  `libvlc.dylib` or `libvlc.so`, and `RADIODROID_VLC_DIR` / `VLC_HOME` /
  `vlc/` folders can point to a bundled or installed runtime.
- Data directories in `DesktopBuildConfig` already choose `%APPDATA%` on
  Windows, `~/Library/Application Support` on macOS and XDG config on Linux.

## What each platform still needs

### macOS

1. **VLC runtime packaging**: build an app image on macOS with the Compose
   plugin's macOS `targetFormats` (`Dmg`), then bundle `libvlc.dylib`,
   `libvlccore.dylib` and `plugins` in the app resources or a sibling `vlc`
   folder. Signing/notarisation is required for distribution; VLC plugins are
   `.dylib` and must match the app architecture (arm64 vs x64; add the JVM
   architecture to the macOS build).
2. **Credential storage**: DPAPI is Windows-only. `CredentialVault` currently
   falls back to an owner-only POSIX file (600, not encrypted). For a release,
   implement a macOS Keychain-backed vault (Security.framework via JNA or a
   Keychain CLI/FFI) behind the same `load/save/clear` interface.
3. **Audio output / loopback**: libVLC handles normal output. A future
   recognition feature would need a different loopback mechanism (see
   `SUZUKI_RECOGNITION.md`).
4. **Menus / dock**: Compose provides a window menu; add native menu
   integration and standard shortcuts for polish.

### Linux

1. **VLC runtime packaging**: Compose Desktop supports `Deb` and `Rpm`
   packaging. Bundle or declare a dependency on `libvlc5` / `vlc-plugin-*`
   (distribution packaging is usually preferable to bundling for system
   codec updates). `findBundledVlc()` already accepts `libvlc.so`.
2. **Credential storage**: same gap as macOS. Use libsecret / Secret Service
   via a keyring binding (or the 600 file fallback for a prototype). Do not
   store tokens in plain settings.
3. **Display/audio**: X11/Wayland Compose output is supported by Compose
   Desktop; libVLC audio uses PulseAudio/PipeWire/ALSA. Verify tray/menu and
   audio device selection on the target distribution.
4. **Packaging metadata**: `.desktop` file, icon, GPL-3.0 licence copy and
   dependency declarations.

## Windows-specific status

- **VLC bundling**: `packagePortableZip` copies `libvlc.dll`,
  `libvlccore.dll`, `plugins/` and VLC licence/readme files to
  `<app>/vlc/`. `VlcAudioPlayer` sets `jna.library.path` and JNA's search path
  *before* loading JNA/VLCJ and skips `NativeDiscovery` when a bundled runtime
  exists. A system-wide VLC can still be used when no bundled runtime is
  present.
- **Credential vault**: DPAPI current-user encryption (`Crypt32Util`) is
  implemented and unit-tested; the vault file contains ciphertext, not the
  session key or token.
- **Installer**: the Compose configuration can create an EXE/MSI image; this
  workspace produced and verified the portable app image + zip to avoid
  requiring a WiX installer run. `TargetFormat.Exe` is configured; MSI can be
  added back when an installer is wanted.
- **Last.fm key**: the application API key/secret is read from untracked
  `local.properties` at build time or from environment/system properties at
  runtime. The portable zip built in this workspace contains the locally
  configured key resource; never publish a build made with a private key if
  that is not intended.
