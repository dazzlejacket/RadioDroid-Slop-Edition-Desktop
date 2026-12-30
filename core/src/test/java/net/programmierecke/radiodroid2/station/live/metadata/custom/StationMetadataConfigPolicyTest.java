package net.programmierecke.radiodroid2.station.live.metadata.custom;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StationMetadataConfigPolicyTest {

    @Test
    void automaticUsesOnlyStreamAndDiscoveryPath() {
        StationMetadataConfig config = new StationMetadataConfig(
                StationMetadataConfig.Mode.AUTOMATIC, StationMetadataConfig.Format.JSON,
                "", "artist", "title");
        assertTrue(config.usesStreamMetadata());
        assertFalse(config.usesCustomEndpoint());
        assertFalse(config.isRecognitionOnly());
        assertTrue(StationMetadataConfig.desktopAvailable(config.mode));
    }

    @Test
    void customUsesOnlyCustomEndpoint() {
        StationMetadataConfig config = new StationMetadataConfig(
                StationMetadataConfig.Mode.CUSTOM, StationMetadataConfig.Format.JSON,
                "https://example.invalid/now", "artist", "title");
        assertFalse(config.usesStreamMetadata());
        assertTrue(config.usesCustomEndpoint());
        assertFalse(config.isRecognitionOnly());
        assertTrue(StationMetadataConfig.desktopAvailable(config.mode));
    }

    @Test
    void srmOnlyIsDisabledAndNeverFallsBack() {
        StationMetadataConfig config = new StationMetadataConfig(
                StationMetadataConfig.Mode.SRM_ONLY, StationMetadataConfig.Format.JSON,
                "", "artist", "title");
        assertFalse(config.usesStreamMetadata());
        assertFalse(config.usesCustomEndpoint());
        assertTrue(config.isRecognitionOnly());
        assertFalse(StationMetadataConfig.desktopAvailable(config.mode));
        String note = StationMetadataConfig.desktopUnavailableNote();
        assertTrue(note.contains("Song identification is not available"));
        assertFalse(note.contains("SRM_ONLY"));
    }

    @Test
    void scrobblingDefaultsOnAndCanBeDisabledPerStation() {
        StationMetadataConfig legacy = new StationMetadataConfig(
                StationMetadataConfig.Mode.AUTOMATIC, StationMetadataConfig.Format.JSON,
                "", "artist", "title");
        assertTrue(legacy.scrobbleEnabled);
        assertTrue(StationMetadataConfig.scrobblingAllowed(legacy));
        assertTrue(StationMetadataConfig.scrobblingAllowed(null));

        StationMetadataConfig disabled = new StationMetadataConfig(
                StationMetadataConfig.Mode.AUTOMATIC, StationMetadataConfig.Format.JSON,
                "", "artist", "title", "", "", "",
                StationMetadataConfig.DEFAULT_REFRESH_SECONDS,
                StationMetadataConfig.DEFAULT_MAX_AGE_SECONDS, false);
        assertFalse(disabled.scrobbleEnabled);
        assertFalse(StationMetadataConfig.scrobblingAllowed(disabled));
    }

}
