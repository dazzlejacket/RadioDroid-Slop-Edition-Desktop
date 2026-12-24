package net.programmierecke.radiodroid2.station.live.metadata;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.List;

import okhttp3.OkHttpClient;

import static org.junit.jupiter.api.Assertions.*;

class AlbumArtMultiSourceTest {
    private static final String STUDIO_ID = "a440bd89-09a3-31b3-aed0-6b8a1a0b7b02";

    @Test
    void musicBrainzCandidatesAndItunesMatchAccurately() throws Exception {
        JSONObject studio = new JSONObject().put("status", "Official").put("title", "Blue").put("date", "1971-06-22")
                .put("release-group", new JSONObject().put("id", STUDIO_ID).put("title", "Blue")
                        .put("primary-type", "Album").put("secondary-types", new JSONArray()));
        JSONObject rec = new JSONObject().put("title", "A Case of You")
                .put("artist-credit", new JSONArray().put(new JSONObject().put("name", "Joni Mitchell")))
                .put("releases", new JSONArray().put(studio));
        JSONObject doc = new JSONObject().put("count", 99).put("recordings", new JSONArray().put(rec));

        List<TrackMetadataSearcher.Cover> ranked = AlbumMatch.musicBrainzCandidates(
                doc, "Joni Mitchell", "A Case of You", "");
        assertEquals(1, ranked.size());
        assertEquals("Blue", ranked.get(0).album);

        JSONObject itunesDoc = new JSONObject().put("results", new JSONArray().put(
                new JSONObject()
                        .put("artistName", "Fleetwood Mac")
                        .put("trackName", "Dreams")
                        .put("collectionName", "Rumours")
                        .put("artworkUrl100", "https://is1-ssl.mzstatic.com/image/thumb/y/100x100bb.jpg")
        ));
        TrackMetadataSearcher.Cover cover = AlbumMatch.itunes(itunesDoc, "Fleetwood Mac", "Dreams", "");
        assertNotNull(cover);
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/y/600x600bb.jpg", cover.url);
    }

    @Test
    void saveDataModePreservesCachedOnlyAndClearCacheEmptiesIndex(@TempDir File tempDir) {
        TrackMetadataSearcher searcher = new TrackMetadataSearcher(new OkHttpClient(), tempDir);
        assertNull(searcher.findCachedOnly("Fleetwood Mac", "Dreams", ""));
        searcher.clearCache();
        assertEquals(0L, searcher.getIndexCacheSizeBytes());
    }
}
