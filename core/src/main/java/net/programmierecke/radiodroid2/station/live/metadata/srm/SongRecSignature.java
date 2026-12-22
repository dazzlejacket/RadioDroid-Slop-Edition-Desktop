/*
 * Ported from RadioDroid (radiodroid-modern)
 * com/mrsep/musicrecognizer/core/recognition/shazam/SongRecSignature.java
 * (JNI ABI from Audile and Chocolate Egg Cream, GPL-3.0-or-later).
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: the native library is a C ABI (vendor/srm-songrecfp,
 * src/capi.rs) bound through JNA instead of JNI natives; the library is
 * bundled as a core resource and extracted read-only before loading, the
 * same way the Android build packages its asset.
 */
package net.programmierecke.radiodroid2.station.live.metadata.srm;

import com.sun.jna.Library;
import com.sun.jna.Native;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Fingerprint signatures through the bundled SongRec engine. */
public final class SongRecSignature {

    /** One URI stays well below 8 KiB; the buffer covers every known case. */
    private static final int URI_BUFFER_BYTES = 8 * 1024;

    private interface SongrecFp extends Library {
        int songrecfp_signature_uri_from_pcm16_mono(
                short[] samples, int sampleCount, int sampleRate, byte[] out, int outLen);
    }

    private static volatile SongrecFp engine;
    private static volatile boolean unavailable;

    private SongRecSignature() {
    }

    /** True when the fingerprint engine is loaded and usable. */
    public static synchronized boolean available() {
        if (unavailable) return false;
        return engine != null || load();
    }

    /**
     * Loads the native engine. A packaged library next to the application (or
     * an explicit system property / environment variable) wins; otherwise the
     * bundled core resource is extracted to a read-only temporary file. The
     * absolute path is handed to JNA so the extracted copy is found directly.
     */
    public static synchronized boolean load() {
        if (engine != null) return true;
        if (unavailable) return false;
        File library = locateLibrary();
        if (library == null) {
            unavailable = true;
            return false;
        }
        try {
            engine = Native.load(library.getAbsolutePath(), SongrecFp.class);
        } catch (Throwable bindFailure) {
            engine = null;
            unavailable = true;
            return false;
        }
        return true;
    }

    private static File locateLibrary() {
        // 1. Explicit override.
        String configured = System.getProperty("radiodroid.srm.lib",
                System.getenv("RADIODROID_SRM_LIB") == null ? "" : System.getenv("RADIODROID_SRM_LIB"));
        if (configured != null && !configured.trim().isEmpty()) {
            File file = new File(configured.trim());
            if (file.isFile()) return file;
        }
        // 2. Next to the working directory (packaged portable layout).
        String appDir = System.getProperty("user.dir", ".");
        String libraryName = libraryFileName();
        File[] neighbours = {
                new File(appDir, libraryName),
                new File(appDir, "songrecfp/" + libraryName),
                new File(appDir, "vlc/../" + libraryName)
        };
        for (File neighbour : neighbours) {
            if (neighbour.isFile()) return neighbour;
        }
        // 3. Bundled resource, extracted read-only like the Android asset.
        try (InputStream source = SongRecSignature.class.getResourceAsStream("/srm/" + libraryName)) {
            if (source == null) return null;
            File extracted = File.createTempFile("srm-", "." + libraryName);
            try (OutputStream destination = new FileOutputStream(extracted)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = source.read(buffer)) >= 0) destination.write(buffer, 0, count);
            }
            if (!extracted.setReadOnly()) throw new IOException("Cannot protect SRM library");
            extracted.deleteOnExit();
            return extracted;
        } catch (IOException unavailable) {
            return null;
        }
    }

    private static String libraryFileName() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("win")) return "songrecfp.dll";
        if (os.contains("mac") || os.contains("darwin")) return "libsongrecfp.dylib";
        return "libsongrecfp.so";
    }

    /**
     * Computes the signature URI of one mono PCM16 window.
     *
     * @throws IllegalStateException when the engine is not available
     * @throws IllegalArgumentException when the engine rejects the window
     */
    public static String fromPcm16Mono(short[] samples, int sampleRate) {
        SongrecFp bound = engine;
        if (bound == null) {
            if (!load()) throw new IllegalStateException("The SRM engine is not available");
            bound = engine;
        }
        if (samples == null || samples.length == 0) {
            throw new IllegalArgumentException("An empty window cannot be fingerprinted");
        }
        byte[] out = new byte[URI_BUFFER_BYTES];
        int written = bound.songrecfp_signature_uri_from_pcm16_mono(
                samples, samples.length, sampleRate, out, out.length);
        if (written <= 0) {
            throw new IllegalArgumentException("The SRM engine rejected the window (code " + written + ")");
        }
        return new String(out, 0, written, StandardCharsets.US_ASCII);
    }
}
