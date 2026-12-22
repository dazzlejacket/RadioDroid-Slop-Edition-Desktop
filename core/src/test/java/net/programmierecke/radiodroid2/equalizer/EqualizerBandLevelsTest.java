/*
 * Ported from RadioDroid (radiodroid-modern) utils/EqualizerBandLevels
 * (itself from xueshi86/RadioDroid, GPL-3.0). Desktop test of the pure rules.
 */
package net.programmierecke.radiodroid2.equalizer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class EqualizerBandLevelsTest {

    @Test
    void encodesAndDecodesRoundTrip() {
        int[] levels = {0, 1500, -300, 750};
        String encoded = EqualizerBandLevels.encode(levels);
        assertEquals("0,1500,-300,750", encoded);
        assertArrayEquals(levels, EqualizerBandLevels.decode(encoded));
    }

    @Test
    void decodeSurvivesBrokenValues() {
        assertEquals(0, EqualizerBandLevels.decode(null).length);
        assertEquals(0, EqualizerBandLevels.decode("  ").length);
        // A broken value is dropped, the rest of the list survives.
        assertArrayEquals(new int[]{100, -200}, EqualizerBandLevels.decode("100,xx,-200"));
    }

    @Test
    void fitsStoredLevelsOntoTheBackendBands() {
        int[] stored = {500, -500};
        int[] fitted = EqualizerBandLevels.fitToBands(stored, DesktopEqualizer.BAND_COUNT,
                -DesktopEqualizer.RANGE_MILLIBEL, DesktopEqualizer.RANGE_MILLIBEL);
        assertEquals(DesktopEqualizer.BAND_COUNT, fitted.length);
        assertEquals(500, fitted[0]);
        assertEquals(-500, fitted[1]);
        for (int i = 2; i < fitted.length; i++) {
            assertEquals(0, fitted[i], "missing bands keep the default level");
        }
        // A wider stored list is cut to the backend's bands.
        int[] wider = new int[DesktopEqualizer.BAND_COUNT + 4];
        wider[DesktopEqualizer.BAND_COUNT - 1] = 900;
        int[] cut = EqualizerBandLevels.fitToBands(wider, DesktopEqualizer.BAND_COUNT, -1500, 1500);
        assertEquals(DesktopEqualizer.BAND_COUNT, cut.length);
        assertEquals(900, cut[DesktopEqualizer.BAND_COUNT - 1]);
        // Out-of-range levels are clamped.
        int[] clamped = EqualizerBandLevels.fitToBands(new int[]{9999, -9999}, 2, -1500, 1500);
        assertArrayEquals(new int[]{1500, -1500}, clamped);
    }

    @Test
    void percentConversionRoundTrips() {
        int min = -1500;
        int max = 1500;
        assertEquals(50, EqualizerBandLevels.toPercent(0, min, max));
        assertEquals(0, EqualizerBandLevels.toPercent(min, min, max));
        assertEquals(100, EqualizerBandLevels.toPercent(max, min, max));
        assertEquals(min, EqualizerBandLevels.fromPercent(0, min, max));
        assertEquals(max, EqualizerBandLevels.fromPercent(100, min, max));
        // Percent values outside the slider range are clamped.
        assertEquals(max, EqualizerBandLevels.fromPercent(120, min, max));
        assertEquals(min, EqualizerBandLevels.fromPercent(-5, min, max));
        // A degenerate range falls back to the middle.
        assertEquals(50, EqualizerBandLevels.toPercent(100, 100, 100));
    }
}
