/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/NormalizationConfidence.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

/**
 * How sure the normalisation is that the title and the artist were found in
 * the text of the station.
 *
 * <p>The app does not guess. When the text of the station is too ambiguous,
 * the confidence is {@link #NONE} and the original text is kept.</p>
 */
public enum NormalizationConfidence {

    /**
     * Nothing was found. The text of the station was kept as it is.
     */
    NONE(0),

    /**
     * Only the name of the station was removed. The rest of the text was kept
     * as it is.
     */
    LOW(1),

    /**
     * The title and the artist were found, but the rule that found them is
     * not certain.
     */
    MEDIUM(2),

    /**
     * The title and the artist were found with a rule that leaves no room for
     * a different reading.
     */
    HIGH(3);

    private final int value;

    NormalizationConfidence(int value) {
        this.value = value;
    }

    /**
     * A number that can be sorted, so that the confidence of two values can be
     * compared.
     */
    public int getValue() {
        return value;
    }
}
