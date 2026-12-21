/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/TrackMetadataSearcher.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmMetadataSearcher;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Blocking catalog lookup, called on the playback service's artwork worker. */
public final class TrackMetadataSearcher {
    public static final class Cover {
        static final Cover AMBIGUOUS = new Cover("", "");
        public final String album;
        public final String url;

        public Cover(String album, String url) {
            this.album = album;
            this.url = url;
        }
    }

    private static final class CacheEntry {
        final Cover cover;
        final long expiry;

        CacheEntry(Cover cover, long expiry) {
            this.cover = cover;
            this.expiry = expiry;
        }
    }

    private final OkHttpClient client;
    private final LfmMetadataSearcher lastFm;
    private final Map<String, CacheEntry> cache = new LinkedHashMap<>(32, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
            return size() > 128;
        }
    };
    private long lastMusicBrainzRequest;

    public TrackMetadataSearcher(OkHttpClient httpClient) {
        client = httpClient.newBuilder().callTimeout(8, TimeUnit.SECONDS).build();
        lastFm = new LfmMetadataSearcher(client);
    }

    public synchronized Cover find(String artist, String title, String album, String apiKey,
                                   boolean useLastFm) {
        String cleanTitle = AlbumMatch.cleanTitle(title);
        String key = (useLastFm ? "lastfm" : "musicbrainz") + '\n'
                + AlbumMatch.key(artist) + '\n' + AlbumMatch.key(cleanTitle) + '\n' + AlbumMatch.key(album);
        if (useLastFm && apiKey.isEmpty()) return null;
        long now = TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
        CacheEntry saved = cache.get(key);
        if (saved != null && now < saved.expiry) return saved.cover;
        Cover cover = null;
        long ttl = TimeUnit.MINUTES.toMillis(15);
        try {
            if (useLastFm) {
                cover = lastFm.findCover(apiKey, artist, cleanTitle, album);
            } else {
                long wait = lastMusicBrainzRequest + 1100 - now;
                if (wait > 0) Thread.sleep(wait);
                lastMusicBrainzRequest = TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
                cover = musicBrainz(artist, cleanTitle, album);
            }
            if (cover != null) ttl = TimeUnit.HOURS.toMillis(12);
        } catch (IOException | JSONException unavailable) {
            ttl = TimeUnit.MINUTES.toMillis(2);
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
            return null;
        }
        if (!Thread.currentThread().isInterrupted()) cache.put(key, new CacheEntry(cover, now + ttl));
        return cover;
    }

    private Cover musicBrainz(String artist, String title, String album) throws IOException, JSONException {
        String query = "recordingaccent:" + phrase(title) + " AND artist:" + phrase(artist)
                + " AND status:official";
        query += album.isEmpty() ? " AND primarytype:album" : " AND release:" + phrase(album);
        HttpUrl url = HttpUrl.get("https://musicbrainz.org/ws/2/recording").newBuilder()
                .addQueryParameter("query", query)
                .addQueryParameter("limit", "50")
                .addQueryParameter("fmt", "json").build();
        Request request = new Request.Builder().url(url)
                .header("User-Agent", "RadioDroid/0.86 (https://github.com/morckx/RadioDroid)")
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) throw new IOException("Catalog unavailable");
            return AlbumMatch.musicBrainz(new JSONObject(response.peekBody(2_000_000).string()),
                    artist, title, album);
        }
    }

    private static String phrase(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    public static boolean isPlaceholder(String url) {
        return url.contains("2a96cbd8b46e442fc41c2b86b821562f");
    }

    public static boolean sameName(String left, String right) {
        return AlbumMatch.same(left, right);
    }
}
