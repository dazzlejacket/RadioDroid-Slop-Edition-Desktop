/*
 * Ported from RadioDroid (radiodroid-modern)
 * station/live/metadata/srm/SrmConfirmationTest.java (SRM phase, 2026-12).
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop additions: provider validation cases and the bundled-engine check.
 */
package net.programmierecke.radiodroid2.station.live.metadata.srm;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SrmConfirmationTest {
    private static SrmConfirmation.Match match(double seconds) {
        return new SrmConfirmation.Match("key", "Artist", "Title", seconds);
    }

    @Test
    void independentlyConfirmsOnce() {
        SrmConfirmation confirmation = new SrmConfirmation();
        assertNull(confirmation.observe(1, 0, 12_000, match(3)));
        assertNull(confirmation.observe(1, 22_000, 34_000, match(25)));
        assertNull(confirmation.observe(2, 11_999, 23_999, match(15)));
        assertNotNull(confirmation.observe(3, 22_000, 34_000, match(25)));
        assertNull(confirmation.observe(4, 44_000, 56_000, match(47)));
    }

    @Test
    void rejectsMismatchedOffsetsAndAmbiguousProviderMatches() throws Exception {
        SrmConfirmation confirmation = new SrmConfirmation();
        assertNull(confirmation.observe(1, 0, 12_000, match(3)));
        assertNull(confirmation.observe(2, 22_000, 34_000, match(3)));
        assertNull(SrmProvider.parse(new org.json.JSONObject(
                "{\"track\":{\"key\":\"key\",\"title\":\"Title\",\"subtitle\":\"Artist\"},"
                        + "\"matches\":[{\"offset\":3},{\"offset\":4}]}")));
    }

    @Test
    void providerValidationRejectsBrokenAnswers() throws Exception {
        org.json.JSONObject valid = new org.json.JSONObject(
                "{\"track\":{\"key\":\"k\",\"title\":\"Title\",\"subtitle\":\"Artist\"},"
                        + "\"matches\":[{\"offset\":12.5,\"timeskew\":0.01,\"frequencyskew\":-0.01}]}");
        SrmConfirmation.Match good = SrmProvider.parse(valid);
        assertNotNull(good);
        assertEquals("k", good.id);
        assertEquals("Artist", good.artist);
        assertEquals("Title", good.title);
        assertEquals(12.5, good.offsetSeconds, 0.0001);

        assertNull(SrmProvider.parse(new org.json.JSONObject(
                "{\"track\":{\"key\":\"k\",\"title\":\"Title\",\"subtitle\":\"Artist\"},"
                        + "\"matches\":[{\"offset\":12.5,\"timeskew\":0.2}]}")));
        assertNull(SrmProvider.parse(new org.json.JSONObject(
                "{\"track\":{\"key\":\"k\",\"title\":\"Title\",\"subtitle\":\"Artist\"},"
                        + "\"matches\":[{\"offset\":-1}]}")));
        assertNull(SrmProvider.parse(new org.json.JSONObject(
                "{\"matches\":[{\"offset\":12.5}]}")));
        assertNull(SrmProvider.parse(new org.json.JSONObject(
                "{\"track\":{\"key\":\"\",\"title\":\"T\",\"subtitle\":\"A\"},"
                        + "\"matches\":[{\"offset\":12.5}]}")));
    }

    @Test
    void tapFillsExactlyOneWindowAndZeroesAfterTake() {
        SrmPcmTap tap = new SrmPcmTap();
        assertTrue(tap.arm(16_000));
        assertFalse(tap.arm(16_000), "a second arm while one is running must be refused");
        short[] chunk = new short[4000];
        for (int i = 0; i < chunk.length; i++) chunk[i] = (short) (i * 7);
        // 12 s at 16 kHz = 192_000 samples; feed in 4_000-sample chunks.
        for (int i = 0; i < 47; i++) {
            tap.feed(chunk, 0, chunk.length);
            assertNull(tap.take(), "the window is not full yet");
        }
        // The 48th chunk fills the window exactly.
        tap.feed(chunk, 0, chunk.length);
        SrmPcmTap.Window window = tap.take();
        assertNotNull(window);
        assertEquals(16_000, window.rate);
        assertEquals(12_000L, window.end - window.start);
        assertEquals(192_000, window.pcm.length);
        assertEquals(21, window.pcm[3]);
        tap.cancel();
        assertTrue(tap.arm(16_000), "a new window can be armed after the last was taken");
    }

    @Test
    void bundledEngineFingerprintsASyntheticWindow() {
        Assumptions.assumeTrue(SongRecSignature.available(),
                "The bundled SRM engine is not available on this host");
        // A 12 s sweep at 16 kHz: the engine must produce a signature URI.
        int rate = 16_000;
        short[] window = new short[rate * SrmPcmTap.SECONDS];
        for (int i = 0; i < window.length; i++) {
            window[i] = (short) (Math.sin(i * 0.05) * 8000.0);
        }
        String uri = SongRecSignature.fromPcm16Mono(window, rate);
        assertNotNull(uri);
        assertTrue(uri.length() > 100, "signature URI should be substantial, got " + uri.length());
        // The same window fingerprints deterministically.
        String again = SongRecSignature.fromPcm16Mono(window, rate);
        assertEquals(uri, again);
    }
}
