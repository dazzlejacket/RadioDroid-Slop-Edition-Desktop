/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/lastfm/LfmMetadataSearcher.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata.lastfm;

import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataSearcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Last.fm cover lookup. Account and scrobble requests use LfmApiClient. */
public final class LfmMetadataSearcher {
    private final OkHttpClient client;

    public LfmMetadataSearcher(OkHttpClient client) {
        this.client = client;
    }

    public TrackMetadataSearcher.Cover findCover(String apiKey, String artist, String title, String album)
            throws IOException, JSONException {
        HttpUrl url = HttpUrl.get("https://ws.audioscrobbler.com/2.0/").newBuilder()
                .addQueryParameter("method", "track.getInfo").addQueryParameter("format", "json")
                .addQueryParameter("api_key", apiKey).addQueryParameter("artist", artist)
                .addQueryParameter("track", title).addQueryParameter("autocorrect", "0").build();
        try (Response response = client.newCall(new Request.Builder().url(url).build()).execute()) {
            if (!response.isSuccessful() || response.body() == null) throw new IOException("Catalog unavailable");
            return parseCover(new JSONObject(response.peekBody(200_000).string()), artist, title, album);
        }
    }

    static TrackMetadataSearcher.Cover parseCover(JSONObject document, String artist, String title,
                                                   String requestedAlbum) {
        JSONObject track = document.optJSONObject("track");
        JSONObject credit = track == null ? null : track.optJSONObject("artist");
        JSONObject album = track == null ? null : track.optJSONObject("album");
        if (credit == null || album == null || !TrackMetadataSearcher.sameName(title, track.optString("name"))
                || !TrackMetadataSearcher.sameName(artist, credit.optString("name"))) return null;
        String name = album.optString("title");
        if (name.isEmpty() || (!requestedAlbum.isEmpty()
                && !TrackMetadataSearcher.sameName(requestedAlbum, name))) return null;
        JSONArray images = album.optJSONArray("image");
        if (images == null) return null;
        for (int i = images.length() - 1; i >= 0; i--) {
            JSONObject image = images.optJSONObject(i);
            if (image == null) continue;
            HttpUrl url = HttpUrl.parse(toHttps(image.optString("#text")));
            if (url != null && url.isHttps() && (url.host().equals("lastfm.freetls.fastly.net")
                        || url.host().equals("lastfm-img.freetls.fastly.net"))
                    && !TrackMetadataSearcher.isPlaceholder(url.encodedPath())) {
                return new TrackMetadataSearcher.Cover(name, url.toString());
            }
        }
        return null;
    }

    static String toHttps(String url) {
        return url != null && url.startsWith("http://") ? "https://" + url.substring(7) : url;
    }
}
