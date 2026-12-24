package net.programmierecke.radiodroid2.station;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StreamQualityTest {

    @Test
    void reportedVsVerifiedDistinctionAndNoInventedFigures() {
        StreamQuality reported = StreamQuality.reported("AAC", 128, false);
        assertFalse(reported.verified);
        assertEquals("AAC 128 kbps", reported.conciseLabel());
        assertEquals("Reported · AAC 128 kbps", reported.nowPlayingLabel());

        StreamQuality unknown = StreamQuality.reported("", 0, false);
        assertTrue(unknown.isEmpty());
        assertEquals("", unknown.conciseLabel());
        assertEquals("", unknown.nowPlayingLabel());

        StreamQuality verified = StreamQuality.verified("audio/mp4a-latm", "mp4a.40.2",
                128_000, 44_100, 2, false);
        assertTrue(verified.verified);
        assertEquals("Verified · AAC 128 kbps · 44.1 kHz · Stereo", verified.nowPlayingLabel());
    }

    @Test
    void hlsAdaptiveAndPreferredQualityScoring() {
        StreamQuality hls = StreamQuality.verified("audio/mp4a-latm", "mp4a.40.5",
                64_000, 48_000, 1, true);
        assertEquals("Verified · Adaptive HLS · AAC+ 64 kbps · 48 kHz · Mono", hls.nowPlayingLabel());
        StreamQuality high = StreamQuality.reported("MP3", 320, false);
        assertTrue(StreamQuality.PreferredQuality.HIGHEST.score(high)
                > StreamQuality.PreferredQuality.HIGHEST.score(hls));
        assertTrue(StreamQuality.PreferredQuality.DATA_SAVER.score(hls)
                > StreamQuality.PreferredQuality.DATA_SAVER.score(high));
    }
}
