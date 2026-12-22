/*
 * Desktop equalizer facts for RadioDroid Desktop.
 *
 * Android reads the band count, frequencies and range from the platform
 * audio effect; libVLC offers ten fixed bands, so these are the desktop's
 * equivalents. The storage rules live in EqualizerBandLevels, ported from
 * RadioDroid.
 *
 * GPL-3.0. See LICENCE.
 */
package net.programmierecke.radiodroid2.equalizer;

import java.util.Arrays;
import java.util.List;

/** The bands and level range of libVLC's equalizer. */
public final class DesktopEqualizer {

    /** libVLC's equalizer has these ten fixed bands. */
    public static final int BAND_COUNT = 10;

    /** The centre frequencies of libVLC's ten bands, in Hz. */
    public static final List<Double> BAND_FREQUENCIES_HZ = Arrays.asList(
            31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0);

    /**
     * The level range the sliders offer, in millibel. Android's default
     * device range is +-1500; libVLC accepts wider values, but the desktop
     * keeps the Android range so the sliders behave the same.
     */
    public static final int RANGE_MILLIBEL = 1500;

    private DesktopEqualizer() {
    }
}
