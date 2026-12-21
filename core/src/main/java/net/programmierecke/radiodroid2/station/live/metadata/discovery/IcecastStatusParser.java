/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/IcecastStatusParser.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * no Android framework dependency. Parsing rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import okhttp3.HttpUrl;

/** A shared origin must match exactly one mount, including case and query. */
final class IcecastStatusParser {
    private IcecastStatusParser() { }

    static DiscoveryTrack parse(String body, HttpUrl stream) throws JSONException {
        Object value = new JSONObject(body).getJSONObject("icestats").opt("source");
        JSONArray sources = value instanceof JSONArray ? (JSONArray) value : new JSONArray();
        if (value instanceof JSONObject) sources.put(value);
        JSONObject match = null;
        JSONObject proxyCandidate = null;
        int proxyCandidates = 0;
        for (int i = 0; i < sources.length(); i++) {
            JSONObject source = sources.getJSONObject(i);
            HttpUrl url = HttpUrl.parse(source.optString("listenurl"));
            if (url != null && url.host().equals(stream.host())
                    && url.encodedPath().equals(stream.encodedPath())
                    && java.util.Objects.equals(url.encodedQuery(), stream.encodedQuery())) {
                proxyCandidate = source;
                proxyCandidates++;
            }
            if (url != null && url.host().equals(stream.host()) && url.port() == stream.port()
                    && url.encodedPath().equals(stream.encodedPath())
                    && java.util.Objects.equals(url.encodedQuery(), stream.encodedQuery())) {
                if (match != null) return null;
                match = source;
            }
        }
        boolean requiresAudio = match == null;
        if (requiresAudio) {
            if (proxyCandidates != 1) return null;
            match = proxyCandidate;
        }
        long stamp = DiscoveryParsers.timestamp(match.optString("metadata_updated"));
        // The platform says when the song started. The song may be longer than
        // the age a record may have, so the record of the current song stays
        // usable for the length of a long song.
        long deadline = stamp > 0 ? stamp + DiscoveryTrack.CURRENT_SONG_LEASE_MS : 0;
        return new DiscoveryTrack(DiscoveryParsers.text(match, "artist"), DiscoveryParsers.text(match, "title"),
                stamp, requiresAudio, deadline);
    }
}
