//! Plain C ABI for desktop builds (Windows, macOS, Linux), bound from the JVM
//! through JNA. No JNI types cross this boundary.

use core::ffi::c_char;

use crate::fingerprinting::algorithm::SignatureGenerator;

/// Computes the Shazam-style signature URI for one mono PCM16 window.
///
/// Writes at most `out_len` bytes into `out`, always NUL-terminated, and
/// returns the number of bytes written without the terminator. Negative
/// return values are errors:
///
/// * `-1`: invalid arguments (null pointer or empty window),
/// * `-2`: PCM preprocessing failed,
/// * `-3`: the output buffer was too small for the URI,
/// * `-4`: the signature could not be encoded.
///
/// Counts use `c_int` (fixed 32 bits) so that JVM bindings through JNA are
/// unambiguous on every desktop platform. The caller keeps ownership of every
/// buffer; the function never reads more than `sample_count` shorts and never
/// writes more than `out_len` bytes.
#[unsafe(no_mangle)]
pub extern "C" fn songrecfp_signature_uri_from_pcm16_mono(
    samples: *const i16,
    sample_count: i32,
    sample_rate: u32,
    out: *mut c_char,
    out_len: i32,
) -> i32 {
    if samples.is_null() || out.is_null() || sample_count <= 0 || out_len <= 0 {
        return -1;
    }
    let window = unsafe { core::slice::from_raw_parts(samples, sample_count as usize) };

    let signature = match SignatureGenerator::make_signature_from_pcm(window, sample_rate) {
        Ok(signature) => signature,
        Err(_) => return -2,
    };
    let uri = match signature.encode_to_uri() {
        Ok(uri) => uri,
        Err(_) => return -4,
    };
    let bytes = uri.as_bytes();
    if bytes.len() + 1 > out_len as usize {
        return -3;
    }
    unsafe {
        core::ptr::copy_nonoverlapping(bytes.as_ptr() as *const c_char, out, bytes.len());
        *out.add(bytes.len()) = 0;
    }
    bytes.len() as i32
}
