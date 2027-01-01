package net.programmierecke.radiodroid2.desktop.core;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.NormalizedTrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizer;
import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig;
import net.programmierecke.radiodroid2.station.live.metadata.custom.TrackFormatRule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DesktopParityVerificationTest {

    @Test
    void appStorePersistsSimpleTrackFormatRulesAcrossRestart(@TempDir File tempDir) {
        AppStore store = new AppStore(tempDir);
        Map<String, StationMetadataConfig> map = new LinkedHashMap<>();
        map.put("station-current", new StationMetadataConfig(
                StationMetadataConfig.Mode.AUTOMATIC,
                StationMetadataConfig.Format.JSON,
                "", "artist", "title", "", "", "", 60, 90, true,
                TrackFormatRule.Format.TRACK_THEN_ARTIST, "-", "on 89.3"));
        store.saveCustomConfigs(map);

        Map<String, StationMetadataConfig> loaded = store.loadCustomConfigs();
        StationMetadataConfig cfg = loaded.get("station-current");
        assertNotNull(cfg);
        assertEquals(TrackFormatRule.Format.TRACK_THEN_ARTIST, cfg.trackFormat);
        assertEquals("-", cfg.trackSeparator);
        assertEquals("on 89.3", cfg.stripText);
        assertTrue(cfg.hasSimpleTrackRule());
    }

    @Test
    void pearlJamTenRadioAndTempleOfTheDogAndNetworkBannersWorkOnDesktop() {
        NormalizedTrackMetadata totd = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Pearl Jam Ten Radio")
                        .rawTitle("Hunger Strike - Temple of the Dog - Temple of the Dog")
                        .source(MetadataSource.STREAM));
        assertEquals("Hunger Strike", totd.getSongTitle());
        assertEquals("Temple of the Dog", totd.getSongArtist());

        NormalizedTrackMetadata bobBanner = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("RADIO BOB! AC/DC")
                        .rawTitle("RADIO BOB - AC/DC Collection")
                        .source(MetadataSource.STREAM));
        assertFalse(bobBanner.hasSong());

        NormalizedTrackMetadata ntsShow = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("NTS Radio 1")
                        .rawTitle("NTS 1 - LEGOWELT (R)")
                        .source(MetadataSource.STREAM));
        assertFalse(ntsShow.hasSong());
        assertEquals("LEGOWELT (R)", ntsShow.getShowName());
    }
}
