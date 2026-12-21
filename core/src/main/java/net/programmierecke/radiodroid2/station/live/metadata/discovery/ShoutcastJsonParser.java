/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/ShoutcastJsonParser.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * no Android framework dependency. Parsing rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.json.JSONArray;
import org.json.JSONObject;
import okhttp3.HttpUrl;

/** The public all-stream summary binds an exact path to a SID before history is requested. */
public final class ShoutcastJsonParser {
    private ShoutcastJsonParser() { }

    public static JSONObject match(String body, HttpUrl stream) throws Exception {
        JSONArray rows = new JSONObject(body).getJSONArray("streams");
        JSONObject found = null;
        String sid = stream.queryParameter("sid");
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            if (row.getInt("id") <= 0 || row.getInt("id") > 999999) continue;
            if (!stream.encodedPath().equals(row.optString("streampath"))) continue;
            if (sid != null && !sid.equals(String.valueOf(row.getInt("id")))) continue;
            if (found != null) return null;
            found = row;
        }
        return found != null && found.optInt("streamstatus") == 1 ? found : null;
    }

    public static DiscoveryTrack status(String body, HttpUrl stream) throws Exception {
        JSONObject row = match(body, stream);
        return row == null ? null : new DiscoveryTrack("", DiscoveryParsers.text(row, "songtitle"), 0);
    }

    public static DiscoveryTrack history(String statistics, String history, HttpUrl stream) throws Exception {
        JSONObject row = match(statistics, stream);
        if (row == null) return null;
        JSONArray entries = new JSONArray(history);
        JSONObject latest = null;
        for (int i = 0; i < entries.length(); i++) {
            JSONObject item = entries.getJSONObject(i);
            if (latest == null || item.getLong("playedat") > latest.getLong("playedat")) latest = item;
            else if (item.getLong("playedat") == latest.getLong("playedat")
                    && !item.getString("title").equals(latest.getString("title"))) return null;
        }
        if (latest == null || !DiscoveryParsers.text(row, "songtitle").equals(latest.getString("title"))) return null;
        return new DiscoveryTrack("", latest.getString("title"), latest.getLong("playedat") * 1000L);
    }
}
