# SRM native fingerprinting

GPL-3.0-or-later sources from Chocolate Egg Cream, local revision
aa2f229ae9d4ea561932fad6c0c1e465c236cda0. Based on Audile
(12ce80f2894248918efa4b1a68a198fc87d80314) and SongRec by marin-m and
aleksey-saenko. PCM resampling and FFT changes follow shazamio-core 2.0.0
(MIT, Copyright 2024 dotX12). See LICENSE-shazamio-core.txt and the
repository's LICENCE. The Java bridge retains Audile's package for JNI.

Build with Rust 1.88 or later, the aarch64-linux-android target and Android
NDK 27.3.13750724. Set CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER to the
NDK's aarch64-linux-android29-clang.cmd on Windows. Set RUSTFLAGS to
-C link-arg=-Wl,-z,max-page-size=16384. From this directory:

    cargo build --release --target aarch64-linux-android --locked

Copy target/aarch64-linux-android/release/libsongrecfp.so to
app/src/main/assets/srm in the RadioDroid project. The bundled
binary matches the donor's local locked-build output, SHA-256
604c8853b38a5fd7b6631dfe585d2bee9c3f44f5b4591fcaa7453c9c348c520e.
