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

    @Test
    void artworkServiceEnforcesLruDiskCapAndCleansOrphanedPartFiles(@TempDir File cacheDir) throws Exception {
        File oldest = new File(cacheDir, "aaa.img");
        File middle = new File(cacheDir, "bbb.img");
        File newest = new File(cacheDir, "ccc.img");
        File orphanPart = new File(cacheDir, "stale.img.part");
        byte[] chunk = new byte[1024];
        java.nio.file.Files.write(oldest.toPath(), chunk);
        java.nio.file.Files.write(middle.toPath(), chunk);
        java.nio.file.Files.write(newest.toPath(), chunk);
        java.nio.file.Files.write(orphanPart.toPath(), chunk);

        long now = System.currentTimeMillis();
        oldest.setLastModified(now - 300_000L);
        middle.setLastModified(now - 200_000L);
        newest.setLastModified(now - 100_000L);
        orphanPart.setLastModified(now - 120_000L);

        // Cap at 2048 bytes -> should remove stale .part and evict oldest .img, keeping middle & newest.
        ArtworkService service = new ArtworkService(new okhttp3.OkHttpClient(), cacheDir, 2048L);
        assertFalse(orphanPart.exists());
        assertFalse(oldest.exists());
        assertTrue(middle.exists());
        assertTrue(newest.exists());
        assertTrue(service.getCacheSizeBytes() <= 2048L);
    }
}
