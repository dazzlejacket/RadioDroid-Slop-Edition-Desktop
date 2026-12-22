//! SongRec-style fingerprinting for RadioDroid Desktop (GPL-3.0+).
//!
//! The fingerprinting core is the vendored SongRec/shazamio algorithm, shared
//! byte-for-byte with the Android build. Android builds register the JNI
//! natives of `SongRecSignature`; desktop builds expose a plain C ABI in
//! `capi` that the JVM binds through JNA.

mod fingerprinting;

#[cfg(target_os = "android")]
mod jni;

#[cfg(not(target_os = "android"))]
mod capi;
