/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/DiscoveryRegistry.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * no Android framework dependency. Parsing rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import okhttp3.HttpUrl;

/** Versioned, bundled exact stream-to-source associations. No station-name heuristics. */
public final class DiscoveryRegistry {
    public static final class Entry {
        public final String id, kind, identity;
        public final HttpUrl endpoint;
        public final JSONObject config;
        private final List<HttpUrl> streams = new ArrayList<>();
        private final List<String> homepageHosts = new ArrayList<>();

        Entry(JSONObject json) throws JSONException {
            id = json.getString("id");
            kind = json.getString("kind");
            identity = json.getString("identity");
            endpoint = HttpUrl.get(json.getString("endpoint"));
            if (!DiscoverySecurity.allowedUrl(endpoint.newBuilder().query(null).build()) || !endpoint.isHttps()
                    || !DiscoveryParsers.supports(kind) || id.isEmpty() || identity.isEmpty()
                    || json.getString("documentation").isEmpty()) {
                throw new JSONException("Invalid metadata source");
            }
            config = json.optJSONObject("config");
            if ("json-path".equals(kind)) {
                validateConfig(config);
            } else if ("spinitron".equals(kind) || "npr-composer".equals(kind) || "npr-cadence".equals(kind)) {
                validateProviderConfig(config);
            }
            JSONArray urls = json.getJSONArray("streams");
            for (int i = 0; i < urls.length(); i++) {
                HttpUrl stream = HttpUrl.get(urls.getString(i));
                if (!DiscoverySecurity.allowedUrl(stream.newBuilder().query(null).build())) {
                    throw new JSONException("Unsafe stream");
                }
                streams.add(stream);
            }
            if (streams.isEmpty()) throw new JSONException("Missing stream identity");
            JSONArray homepages = json.optJSONArray("homepages");
            if (homepages != null) {
                if (homepages.length() > 16) throw new JSONException("Too many homepages");
                for (int i = 0; i < homepages.length(); i++) {
                    String host = normalizeHost(homepages.optString(i, ""));
                    if (host.isEmpty() || !host.contains(".")) {
                        throw new JSONException("Invalid homepage host");
                    }
                    if (!homepageHosts.contains(host)) {
                        homepageHosts.add(host);
                    }
                }
            }
            if (kind.equals("instant-audio") && (!identity.equals("11/melodia")
                    || !endpoint.toString().equals("https://api.instant.audio/data/playlist/11/melodia"))) {
                throw new JSONException("Unapproved Instant Audio endpoint");
            }
        }

        private static void validateConfig(JSONObject config) throws JSONException {
            if (config == null) throw new JSONException("Missing json-path config");
            if (!safePath(config.optString("artistPath", ""))
                    || !safePath(config.optString("titlePath", ""))) {
                throw new JSONException("Missing json-path field mapping");
            }
            for (String key : new String[]{"albumPath", "artworkPath", "timestampPath", "durationPath"}) {
                String value = config.optString(key, "");
                if (!value.isEmpty() && !safePath(value)) {
                    throw new JSONException("Invalid json-path " + key);
                }
            }
            String zone = config.optString("timezone", "");
            if (!zone.isEmpty() && !zone.matches("[A-Za-z0-9_+\\-/]{1,64}")) {
                throw new JSONException("Invalid timezone");
            }
            validateFilters(config.optJSONArray("filters"));
        }

        private static void validateProviderConfig(JSONObject config) throws JSONException {
            if (config == null) return;
            String zone = config.optString("timezone", "");
            if (!zone.isEmpty() && !zone.matches("[A-Za-z0-9_+\\-/]{1,64}")) {
                throw new JSONException("Invalid timezone");
            }
            validateFilters(config.optJSONArray("filters"));
        }

        private static void validateFilters(JSONArray filters) throws JSONException {
            if (filters != null) {
                if (filters.length() > 64) throw new JSONException("Too many filters");
                for (int i = 0; i < filters.length(); i++) {
                    Object item = filters.opt(i);
                    if (!(item instanceof String) || ((String) item).length() > 200) {
                        throw new JSONException("Invalid filter");
                    }
                }
            }
        }

        private static boolean safePath(String path) {
            return path != null && path.matches("[A-Za-z0-9_$.\\-\\[\\]]{1,120}");
        }

        private static String normalizeHost(String raw) {
            if (raw == null) return "";
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) return "";
            HttpUrl parsed = trimmed.contains("://") ? HttpUrl.parse(trimmed) : HttpUrl.parse("https://" + trimmed);
            if (parsed == null || !DiscoverySecurity.allowedHost(parsed)) return "";
            String host = parsed.host().toLowerCase(Locale.ROOT);
            return host.startsWith("www.") ? host.substring(4) : host;
        }

        boolean matches(HttpUrl stream) {
            return stream != null && streams.contains(stream);
        }

        boolean matchesHomepage(HttpUrl homePageUrl) {
            if (homePageUrl == null || homepageHosts.isEmpty()) return false;
            String host = homePageUrl.host().toLowerCase(Locale.ROOT);
            if (host.startsWith("www.")) host = host.substring(4);
            return homepageHosts.contains(host);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public DiscoveryRegistry(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        if (root.getInt("version") != 1) throw new JSONException("Unknown registry version");
        JSONArray sources = root.getJSONArray("sources");
        for (int i = 0; i < sources.length(); i++) {
            Entry entry = new Entry(sources.getJSONObject(i));
            for (Entry other : entries) {
                if (other.id.equals(entry.id)) throw new JSONException("Duplicate source id");
            }
            entries.add(entry);
        }
    }

    /** Number of validated bundled connectors (desktop accessor). */
    public int size() {
        return entries.size();
    }

    public Entry find(HttpUrl stream, String manualId) {
        Entry found = null;
        for (Entry entry : entries) {
            if (entry.matches(stream) && (manualId.isEmpty() || manualId.equals(entry.id))) {
                if (found != null) return null;
                found = entry;
            }
        }
        return found;
    }

    /**
     * Matches an existing station to a bundled metadata provider.
     * Exact stream URL matches take precedence; if none matches, an unambiguous
     * station homepage host match is used (e.g. alternate bitrate or mount of the same station).
     */
    public Entry find(StationFacts facts, String manualId) {
        if (facts == null) return null;
        Entry byStream = find(facts.streamUrl, manualId);
        if (byStream != null) return byStream;
        if (facts.homePageUrl == null) return null;
        Entry found = null;
        for (Entry entry : entries) {
            if (entry.matchesHomepage(facts.homePageUrl) && (manualId.isEmpty() || manualId.equals(entry.id))) {
                if (found != null) return null;
                found = entry;
            }
        }
        return found;
    }

    /** Finds a bundled config for a binding remembered from an earlier run. */
    public Entry findByEndpoint(HttpUrl endpoint, String kind) {
        for (Entry entry : entries) {
            if (entry.endpoint.equals(endpoint) && entry.kind.equals(kind)) {
                return entry;
            }
        }
        return null;
    }
}
