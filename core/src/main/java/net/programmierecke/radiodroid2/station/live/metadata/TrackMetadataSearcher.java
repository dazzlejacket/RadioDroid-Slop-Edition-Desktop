/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/TrackMetadataSearcher.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmMetadataSearcher;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Blocking catalog lookup, called on the playback service's artwork worker. */
public final class TrackMetadataSearcher {
    private static final String INDEX_FILE_NAME = "cover-index.json";
    private static final int MAX_MEMORY_ENTRIES = 256;
    private static final int MAX_DISK_ENTRIES = 1000;
    private static final long POSITIVE_TTL_MS = TimeUnit.DAYS.toMillis(30);
    private static final long NEGATIVE_TTL_MS = TimeUnit.MINUTES.toMillis(15);
    private static final long ERROR_TTL_MS = TimeUnit.MINUTES.toMillis(2);

    public static final class Cover {
        static final Cover AMBIGUOUS = new Cover("", "", "");
        public final String album;
        public final String url;
        public final String source;

        public Cover(String album, String url) {
            this(album, url, "");
        }

        public Cover(String album, String url, String source) {
            this.album = album == null ? "" : album;
            this.url = url == null ? "" : url;
            this.source = source == null ? "" : source;
        }
    }

    private static final class CacheEntry {
        final Cover cover;
        final long expiryEpochMs;

        CacheEntry(Cover cover, long expiryEpochMs) {
            this.cover = cover;
            this.expiryEpochMs = expiryEpochMs;
        }
    }

    private final OkHttpClient client;
    private final LfmMetadataSearcher lastFm;
    private final File cacheDir;
    private final Map<String, CacheEntry> cache = new LinkedHashMap<String, CacheEntry>(64, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
            return size() > MAX_MEMORY_ENTRIES;
        }
    };
    private boolean diskLoaded;
    private long lastMusicBrainzRequest;

    public TrackMetadataSearcher(OkHttpClient httpClient) {
        this(httpClient, null);
    }

    public TrackMetadataSearcher(OkHttpClient httpClient, File cacheDir) {
        this.client = httpClient.newBuilder()
                .callTimeout(8, TimeUnit.SECONDS)
                .followRedirects(true)
                .build();
        this.lastFm = new LfmMetadataSearcher(this.client);
        this.cacheDir = cacheDir;
        if (cacheDir != null) {
            //noinspection ResultOfMethodCallIgnored
            cacheDir.mkdirs();
        }
    }

    public synchronized Cover find(String artist, String title, String album, String apiKey,
                                   boolean useLastFm) {
        return findBestCover(artist, title, album, apiKey, useLastFm, true);
    }

    public synchronized Cover findBestCover(String artist, String title, String album,
                                            String apiKey, boolean preferLastFm,
                                            boolean allowExternalLookup) {
        if (artist == null || title == null) return null;
        String cleanArtist = artist.trim();
        String cleanTitle = AlbumMatch.cleanTitle(title);
        String cleanAlbum = album == null ? "" : album.trim();
        if (cleanArtist.isEmpty() || cleanTitle.isEmpty()) return null;

        ensureDiskLoaded();
        String key = cacheKey(cleanArtist, cleanTitle, cleanAlbum);
        long now = System.currentTimeMillis();
        CacheEntry saved = cache.get(key);
        if (saved != null && now < saved.expiryEpochMs) {
            return saved.cover;
        }
        if (!allowExternalLookup) {
            return null;
        }

        String safeKey = apiKey == null ? "" : apiKey.trim();
        Cover cover = null;
        boolean hadError = false;
        try {
            if (preferLastFm && !safeKey.isEmpty()) {
                cover = tryLastFm(safeKey, cleanArtist, cleanTitle, cleanAlbum);
            }
            if (cover == null) {
                cover = tryMusicBrainzWithCoverArtArchive(cleanArtist, cleanTitle, cleanAlbum);
            }
            if (cover == null && !preferLastFm && !safeKey.isEmpty()) {
                cover = tryLastFm(safeKey, cleanArtist, cleanTitle, cleanAlbum);
            }
            if (cover == null || (cleanAlbum.isEmpty() && AlbumMatch.isSecondaryAlbumTitle(cover.album))) {
                Cover itunesCover = tryItunes(cleanArtist, cleanTitle, cleanAlbum);
                if (itunesCover != null && (cover == null || !AlbumMatch.isSecondaryAlbumTitle(itunesCover.album))) {
                    cover = itunesCover;
                }
            }
        } catch (InterruptedException cancelled) {
            Thread.currentThread().interrupt();
            return null;
        }

        long ttl = cover != null ? POSITIVE_TTL_MS : NEGATIVE_TTL_MS;
        if (!Thread.currentThread().isInterrupted()) {
            cache.put(key, new CacheEntry(cover, now + ttl));
            if (cover != null && !cover.url.isEmpty()) {
                persistDiskCache();
            }
        }
        return cover;
    }

    public synchronized Cover findCachedOnly(String artist, String title, String album) {
        return findBestCover(artist, title, album, "", false, false);
    }

    public synchronized void clearCache() {
        cache.clear();
        diskLoaded = true;
        if (cacheDir != null) {
            File index = new File(cacheDir, INDEX_FILE_NAME);
            if (index.exists()) {
                //noinspection ResultOfMethodCallIgnored
                index.delete();
            }
        }
    }

    public synchronized long getIndexCacheSizeBytes() {
        if (cacheDir == null) return 0L;
        File index = new File(cacheDir, INDEX_FILE_NAME);
        return index.isFile() ? index.length() : 0L;
    }

    private Cover tryLastFm(String apiKey, String artist, String title, String album) {
        try {
            Cover found = lastFm.findCover(apiKey, artist, title, album);
            if (found != null && !found.url.isEmpty() && !isPlaceholder(found.url)) {
                return new Cover(found.album, found.url, "Last.fm");
            }
        } catch (IOException | JSONException ignored) {
        }
        return null;
    }

    private Cover tryMusicBrainzWithCoverArtArchive(String artist, String title, String album)
            throws InterruptedException {
        try {
            long now = System.currentTimeMillis();
            long wait = lastMusicBrainzRequest + 1100L - now;
            if (wait > 0) Thread.sleep(wait);
            lastMusicBrainzRequest = System.currentTimeMillis();

            String query = "recordingaccent:" + phrase(title) + " AND artist:" + phrase(artist)
                    + " AND status:official";
            if (!album.isEmpty()) {
                query += " AND release:" + phrase(album);
            }
            HttpUrl url = HttpUrl.get("https://musicbrainz.org/ws/2/recording").newBuilder()
                    .addQueryParameter("query", query)
                    .addQueryParameter("limit", "25")
                    .addQueryParameter("fmt", "json")
                    .build();
            Request request = new Request.Builder().url(url)
                    .header("User-Agent", "RadioDroidDesktop/1.0 (https://github.com/morckx/RadioDroid)")
                    .build();
            try (Response response = client.newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) return null;
                JSONObject doc = new JSONObject(response.peekBody(2_000_000).string());
                List<Cover> candidates = AlbumMatch.musicBrainzCandidates(doc, artist, title, album);
                int checked = 0;
                for (Cover candidate : candidates) {
                    if (checked >= 3) break;
                    checked++;
                    if (verifyImageExists(candidate.url)) {
                        return candidate;
                    }
                }
            }
        } catch (IOException | JSONException ignored) {
        }
        return null;
    }

    private boolean verifyImageExists(String urlString) {
        HttpUrl url = HttpUrl.parse(urlString);
        if (url == null) return false;
        Request head = new Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "RadioDroidDesktop/1.0 (https://github.com/morckx/RadioDroid)")
                .build();
        try (Response response = client.newCall(head).execute()) {
            return response.isSuccessful();
        } catch (IOException ignored) {
            return false;
        }
    }

    private Cover tryItunes(String artist, String title, String album) {
        try {
            String term = AlbumMatch.cleanArtistBase(artist) + " " + title;
            HttpUrl url = HttpUrl.get("https://itunes.apple.com/search").newBuilder()
                    .addQueryParameter("term", term)
                    .addQueryParameter("media", "music")
                    .addQueryParameter("entity", "song")
                    .addQueryParameter("limit", "25")
                    .build();
            Request request = new Request.Builder().url(url)
                    .header("User-Agent", "RadioDroidDesktop/1.0 (https://github.com/morckx/RadioDroid)")
                    .build();
            try (Response response = client.newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) return null;
                JSONObject doc = new JSONObject(response.peekBody(500_000).string());
                return AlbumMatch.itunes(doc, artist, title, album);
            }
        } catch (IOException | JSONException ignored) {
            return null;
        }
    }

    private static String cacheKey(String artist, String cleanTitle, String album) {
        return AlbumMatch.key(artist) + '\n' + AlbumMatch.key(cleanTitle) + '\n' + AlbumMatch.key(album);
    }

    private void ensureDiskLoaded() {
        if (diskLoaded) return;
        diskLoaded = true;
        if (cacheDir == null) return;
        File index = new File(cacheDir, INDEX_FILE_NAME);
        if (!index.isFile() || index.length() == 0) return;
        try {
            String json = readFileUtf8(index);
            JSONObject root = new JSONObject(json);
            long now = System.currentTimeMillis();
            Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONObject entry = root.optJSONObject(k);
                if (entry == null) continue;
                long expiry = entry.optLong("expiry", 0L);
                if (expiry <= now) continue;
                String url = entry.optString("url", "");
                if (url.isEmpty()) continue;
                String album = entry.optString("album", "");
                String source = entry.optString("source", "Cache");
                cache.put(k, new CacheEntry(new Cover(album, url, source), expiry));
            }
        } catch (Exception ignored) {
        }
    }

    private void persistDiskCache() {
        if (cacheDir == null) return;
        try {
            //noinspection ResultOfMethodCallIgnored
            cacheDir.mkdirs();
            JSONObject root = new JSONObject();
            long now = System.currentTimeMillis();
            int written = 0;
            for (Map.Entry<String, CacheEntry> e : cache.entrySet()) {
                if (written >= MAX_DISK_ENTRIES) break;
                CacheEntry val = e.getValue();
                if (val == null || val.cover == null || val.cover.url.isEmpty() || val.expiryEpochMs <= now) {
                    continue;
                }
                JSONObject obj = new JSONObject();
                obj.put("album", val.cover.album);
                obj.put("url", val.cover.url);
                obj.put("source", val.cover.source);
                obj.put("expiry", val.expiryEpochMs);
                root.put(e.getKey(), obj);
                written++;
            }
            File temp = new File(cacheDir, INDEX_FILE_NAME + ".tmp");
            File target = new File(cacheDir, INDEX_FILE_NAME);
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (target.exists()) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
            }
            //noinspection ResultOfMethodCallIgnored
            temp.renameTo(target);
        } catch (Exception ignored) {
        }
    }

    private static String readFileUtf8(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String phrase(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    public static boolean isPlaceholder(String url) {
        return url != null && url.contains("2a96cbd8b46e442fc41c2b86b821562f");
    }

    public static boolean sameName(String left, String right) {
        return AlbumMatch.same(left, right);
    }
}
