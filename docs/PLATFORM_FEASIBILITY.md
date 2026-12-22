# Platform feasibility and packaging: macOS first, Windows verified, Linux next

## Status summary (2026-12-22)

| Platform | Build / package | Runtime verification | Credential vault |
|---|---|---|---|
| **macOS** (first target) | Configured: Compose `TargetFormat.Dmg`, `createDistributable` + `packageDmg`, bundled VLC staged into `RadioDroid.app/Contents/Resources/vlc/lib` + `plugins`; the SongRec fingerprint `libsongrecfp.dylib` is built on the runner (`cargo build --release --target aarch64-apple-darwin`) and bundled as a core resource so recognition works. GitHub Actions workflow `.github/workflows/macos-ci.yml` on the **current** runners **macos-15 and macos-26** (the retired macos-13 label was removed): tests, engine build, `.dmg`, bundle verification, artifact upload. **Not run from this host; the workflow has not been triggered/pushed.** | **Unverified** (no macOS host in this workspace). | macOS Keychain via `/usr/bin/security`, one generic-password item, in-memory cache to avoid repeated prompts, legacy owner-only file migration, owner-only fallback if Keychain refuses. Unit-tested with a fake security-tool runner, not on a real Mac. |
| **Windows** | Verified: `packagePortableZip` produces `RadioDroid-1.0.0-windows-x64-portable.zip` with bundled libVLC 3.0.24 + plugins; the SongRec `songrecfp.dll` rides inside the app resources and is extracted read-only on first use. | Built and smoke-launched from an extracted copy; real playback/metadata/reconnect/scrobble/backup, HLS recording, rewind/time shift, the equalizer, the headless OS-task capture and the SRM engine exercised headlessly through the same backend and bundled VLC. UI shell includes menu bar/tray/mini-player, global media keys via `RegisterHotKey`. | Windows DPAPI (current-user) in `credentials.dat`, cached in memory. Verified by unit tests and the auth-only live check. |
| **Linux** | Same Compose code path and `TargetFormat.Deb`; system libVLC (`libvlc.so`) discovery checks flat and `lib/x86_64-linux-gnu` / `lib/aarch64-linux-gnu` layouts. The SongRec engine builds as `libsongrecfp.so` from the same crate. **Not built or run here.** | **Unverified**. The OS scheduling contract names systemd user timers but they are not wired on this build. | Secret Service via `secret-tool`, same single-item/cache behaviour and owner-only fallback. Unit-tested with a fake runner, not on a real Linux desktop. |

## macOS details

### Packaging and VLC bundling

- `composeApp/build.gradle` selects `TargetFormat.Dmg` on macOS hosts.
- `prepareBundledVlcMac` copies `libvlc*.dylib` and `libvlccore*.dylib` into
  `vlc/lib/` and `plugins/` into `vlc/plugins/`, creating canonical
  `libvlc.dylib` / `libvlccore.dylib` copies if VLC.app only provides versioned
  names/symlinks. The source defaults to
  `/Applications/VLC.app/Contents/MacOS` and can be overridden with
  `-PvlcMacSourceDir=...` or `RADIODROID_VLC_MAC_DIR`.
- `addBundledVlcToMacApp` copies the staged `vlc/` folder and `LICENCE` into
  `RadioDroid.app/Contents/Resources/`; `packageDmg` depends on that task.
- `VlcAudioPlayer.findBundledVlc()` checks `compose.application.resources.dir/vlc`,
  `Contents/Resources/vlc`, `Contents/MacOS/vlc`, `user.dir/vlc`, JAR-relative
  `Contents/Resources/vlc`, and inside candidates also the `lib/` subfolder.
  This matches both a Windows flat layout and the macOS `lib/` + `plugins/`
  VLC.app layout.
- `.github/workflows/macos-ci.yml`: installs VLC via Homebrew cask, derives
  `RADIODROID_VLC_MAC_DIR`, runs `./gradlew :core:test :composeApp:jvmTest`,
  then `./gradlew :composeApp:createDistributable :composeApp:packageDmg`,
  verifies `Contents/Resources/vlc/lib/libvlc.dylib`,
  `lib/libvlccore.dylib`, `plugins/` and `LICENCE`, computes SHA-256 and uploads
  the `.dmg` artifact. It also prints the runner/JDK architecture and `file`
  output so an architecture mismatch (VLC vs JVM) is visible in the log.
- Distribution still needs Developer ID signing and notarisation; these are not
  configured and no signed/notarised build exists. macOS runtime behaviour
  (audio device output, Keychain prompts, menu-bar/tray, media keys) is
  **unverified on this Windows host**.

### UI/shell on macOS

- Compose Desktop `MenuBar`, `Tray` (shown in the macOS menu bar when
  supported) and an always-on-top mini-player `Window` are implemented.
- Media keys are handled while a RadioDroid window has focus. Global macOS
  media-key/Now Playing integration (MPNowPlayingInfoCenter / MPRemoteCommandCenter)
  is not implemented in this prototype; the Settings screen states the active
  integration honestly. No claim of macOS system media-key support is made.

## Windows details

- Bundled VLC packaging: `prepareBundledVlc` copies `libvlc.dll`,
  `libvlccore.dll`, `plugins/` and VLC licence/readme files into the app image's
  `vlc/` folder; `packagePortableZip` writes the portable zip.
- `VlcAudioPlayer` sets `jna.library.path` and JNA's search path before loading
  JNA/VLCJ and skips `NativeDiscovery` when a bundled runtime is found.
- Vault: DPAPI current-user encryption (`Crypt32Util`), unit tested and checked
  by the auth-only live run; plaintext secret absent from the file, disconnect
  removes it.
- Shell: menu bar, tray icon, mini-player window, and global media keys via
  `RegisterHotKey` on a dedicated thread. If Windows refuses hotkey
  registration, the UI reports that global media keys are inactive and
  window-focused key handling remains.
- Last.fm application key/secret are read from untracked `local.properties` at
  build time or environment/system properties at runtime. The portable zip
  built in this workspace embeds the locally configured key resource; never
  publish a build made with a private key if that is not intended.

## Linux details

- Same Compose Desktop code; `TargetFormat.Deb` selected on Linux hosts.
- System libVLC discovery accepts `libvlc.so` in the executable folder,
  `runtime/vlc`, `VLC_HOME`/`RADIODROID_VLC_DIR`, or common system library
  folders checked through JNA. Distribution packaging should depend on
  `libvlc5` and the needed `vlc-plugin-*` packages rather than bundling
  distribution binaries.
- Vault: `secret-tool` (libsecret) single item, fallback to owner-only POSIX
  600 file with honest description.
- Not built or run on Linux in this workspace; no runtime claim is made.
