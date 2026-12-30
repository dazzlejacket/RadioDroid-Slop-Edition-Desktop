package net.programmierecke.radiodroid2.discovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

class DiscoveryRecommenderTest {

    private static DiscoveryStation station(
            String id, String name, String tags, String lang,
            int bitrate, int votes, int trend, boolean working, String homepage) {
        return new DiscoveryStation(id, name, tags, lang, "US", "MP3", bitrate, votes, votes * 2, trend, working, homepage);
    }

    @Test
    void ranksMatchingStationsAndExcludesNewsTalkForMusicListener() {
        DiscoveryStation wfmu = station("fav-wfmu", "WFMU", "freeform, indie, eclectic", "english", 128, 500, 2, true, "https://wfmu.org");
        TasteProfile profile = TasteProfile.build(
                Collections.singletonList(wfmu),
                Collections.emptyList(),
                TasteProfile.inferArchiveHintTags(Collections.singletonList("wfmu")),
                new HashSet<>(Collections.singletonList("dismissed-1")),
                Collections.emptySet()
        );

        List<DiscoveryStation> candidates = Arrays.asList(
                wfmu,
                station("dismissed-1", "Dismissed", "freeform, indie", "english", 128, 900, 5, true, "https://dismissed.org"),
                station("fox-news", "Fox News Radio", "news, talk, politics", "english", 128, 99999, 10, true, "https://foxnews.com"),
                station("match-1", "KFJC 89.7", "freeform, indie, college", "english", 128, 250, 1, true, "https://kfjc.org"),
                station("match-2", "KEXP 90.3", "indie, alternative", "english", 128, 1200, 3, true, "https://kexp.org")
        );

        List<DiscoveryRecommender.Recommendation> ranked = DiscoveryRecommender.rank(profile, candidates, 10);
        assertEquals(2, ranked.size());
        assertEquals("match-1", ranked.get(0).station.id);
        assertTrue(ranked.get(0).reason.contains("Freeform"));
        for (DiscoveryRecommender.Recommendation rec : ranked) {
            assertFalse("fox-news".equals(rec.station.id));
        }
    }

    @Test
    void coldStartUsesDiverseDefaultQueryTags() {
        TasteProfile cold = TasteProfile.build(null, null, null, null, null);
        assertTrue(cold.isColdStart());
        assertEquals(Arrays.asList("indie", "jazz", "electronic", "classical"), DiscoveryRecommender.queryTagsFor(cold, 4));
    }
}
