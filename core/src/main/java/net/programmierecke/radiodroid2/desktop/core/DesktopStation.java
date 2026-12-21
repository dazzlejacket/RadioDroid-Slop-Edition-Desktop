package net.programmierecke.radiodroid2.desktop.core;

import java.util.Locale;

import org.json.JSONObject;

/**
 * A Radio Browser station as needed by the desktop client.
 *
 * <p>The JSON field names follow the proven RadioDroid / Radio Browser
 * station schema (stationuuid, url_resolved, favicon, tags, codec, bitrate,
 * votes, clickcount, lastcheckok, hls). This is a small desktop value object
 * instead of the Android Parcelable DataRadioStation.</p>
 */
public final class DesktopStation {
    private final String id;
    private final String name;
    private final String url;
    private final String urlResolved;
    private final String homepage;
    private final String favicon;
    private final String tags;
    private final String country;
    private final String countryCode;
    private final String state;
    private final String language;
    private final String codec;
    private final int bitrate;
    private final int votes;
    private final int clickCount;
    private final boolean lastCheckOk;
    private final boolean hls;

    private DesktopStation(String id, String name, String url, String urlResolved,
                           String homepage, String favicon, String tags, String country,
                           String countryCode, String state, String language, String codec,
                           int bitrate, int votes, int clickCount, boolean lastCheckOk, boolean hls) {
        this.id = id == null ? "" : id.trim();
        this.name = name == null ? "" : name.trim();
        this.url = url == null ? "" : url.trim();
        this.urlResolved = urlResolved == null ? "" : urlResolved.trim();
        this.homepage = homepage == null ? "" : homepage.trim();
        this.favicon = favicon == null ? "" : favicon.trim();
        this.tags = tags == null ? "" : tags.trim();
        this.country = country == null ? "" : country.trim();
        this.countryCode = countryCode == null ? "" : countryCode.trim().toUpperCase(Locale.ROOT);
        this.state = state == null ? "" : state.trim();
        this.language = language == null ? "" : language.trim();
        this.codec = codec == null ? "" : codec.trim();
        this.bitrate = Math.max(0, bitrate);
        this.votes = Math.max(0, votes);
        this.clickCount = Math.max(0, clickCount);
        this.lastCheckOk = lastCheckOk;
        this.hls = hls;
    }

    public static DesktopStation fromJson(JSONObject o) {
        return new DesktopStation(
                o.optString("stationuuid", ""),
                o.optString("name", ""),
                o.optString("url", ""),
                o.optString("url_resolved", ""),
                o.optString("homepage", ""),
                o.optString("favicon", ""),
                o.optString("tags", ""),
                o.optString("country", ""),
                o.optString("countrycode", ""),
                o.optString("state", ""),
                o.optString("language", ""),
                o.optString("codec", ""),
                optInt(o, "bitrate"),
                optInt(o, "votes"),
                optInt(o, "clickcount"),
                o.optInt("lastcheckok", 1) != 0,
                o.optInt("hls", 0) != 0);
    }

    private static int optInt(JSONObject o, String key) {
        Object value = o.opt(key);
        if (value instanceof Number) return ((Number) value).intValue();
        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    public JSONObject toJson() {
        return new JSONObject()
                .put("stationuuid", id)
                .put("name", name)
                .put("url", url)
                .put("url_resolved", urlResolved)
                .put("homepage", homepage)
                .put("favicon", favicon)
                .put("tags", tags)
                .put("country", country)
                .put("countrycode", countryCode)
                .put("state", state)
                .put("language", language)
                .put("codec", codec)
                .put("bitrate", bitrate)
                .put("votes", votes)
                .put("clickcount", clickCount)
                .put("lastcheckok", lastCheckOk ? 1 : 0)
                .put("hls", hls ? 1 : 0);
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getUrl() { return url; }
    public String getUrlResolved() { return urlResolved; }
    public String getHomepage() { return homepage; }
    public String getFavicon() { return favicon; }
    public String getTags() { return tags; }
    public String getCountry() { return country; }
    public String getCountryCode() { return countryCode; }
    public String getState() { return state; }
    public String getLanguage() { return language; }
    public String getCodec() { return codec; }
    public int getBitrate() { return bitrate; }
    public int getVotes() { return votes; }
    public int getClickCount() { return clickCount; }
    public boolean isLastCheckOk() { return lastCheckOk; }
    public boolean isHls() { return hls; }

    /** The stable key used by favourites, history and custom metadata. */
    public String key() {
        return !id.isEmpty() ? id : getPlaybackUrl();
    }

    /** The resolved stream address when available, otherwise the listed url. */
    public String getPlaybackUrl() {
        return !urlResolved.isEmpty() ? urlResolved : url;
    }

    /** A compact subtitle such as "Jazz, Soul · US · MP3 128 kbps". */
    public String describe() {
        StringBuilder b = new StringBuilder();
        if (!tags.isEmpty()) {
            String[] parts = tags.split(",");
            int shown = 0;
            for (String part : parts) {
                String value = part.trim();
                if (value.isEmpty()) continue;
                if (shown > 0) b.append(", ");
                b.append(value);
                shown++;
                if (shown == 3) break;
            }
        }
        if (!country.isEmpty()) {
            if (b.length() > 0) b.append(" · ");
            b.append(country);
        }
        if (!codec.isEmpty() || bitrate > 0) {
            if (b.length() > 0) b.append(" · ");
            b.append(codec.isEmpty() ? "Audio" : codec);
            if (bitrate > 0) b.append(' ').append(bitrate).append(" kbps");
        }
        if (b.length() == 0) b.append(language);
        return b.toString();
    }
}
