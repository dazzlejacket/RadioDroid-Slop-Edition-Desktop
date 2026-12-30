package net.programmierecke.radiodroid2.desktop.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import net.programmierecke.radiodroid2.radiobrowser.DirectoryAccess;
import net.programmierecke.radiodroid2.radiobrowser.MirrorCircuit;
import net.programmierecke.radiodroid2.radiobrowser.RequestGate;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Live Radio Browser directory access.
 *
 * <p>Uses RadioDroid's ported {@link DirectoryAccess}, {@link MirrorCircuit}
 * and {@link RequestGate} so mirror failover, mirror cooldown and duplicate
 * request suppression behave exactly like the Android app. An in-memory last
 * answer per query keeps the directory usable during a short outage.</p>
 */
public final class RadioBrowserClient {

    public enum BrowseMode {
        TOP_CLICK("topclick"),
        TOP_VOTE("topvote"),
        CHANGED_LATELY("lastchange"),
        TRENDING("lastclick"),
        SEARCH("search"),
        COUNTRY("country"),
        TAG("tag");

        public final String wireName;

        BrowseMode(String wireName) {
            this.wireName = wireName;
        }

        public static BrowseMode fromWire(String value) {
            for (BrowseMode mode : values()) {
                if (mode.wireName.equalsIgnoreCase(value)) return mode;
            }
            return TOP_CLICK;
        }
    }

    public static final class StationsResult {
        public final List<DesktopStation> stations;
        public final String mirror;
        public final boolean fromCache;
        public final String error;

        StationsResult(List<DesktopStation> stations, String mirror, boolean fromCache, String error) {
            this.stations = stations;
            this.mirror = mirror;
            this.fromCache = fromCache;
            this.error = error;
        }
    }

    /** Mirrors used by RadioDroid; all.api is a round-robin entry point. */
    public static final List<String> DEFAULT_MIRRORS = Collections.unmodifiableList(Arrays.asList(
            "all.api.radio-browser.info",
            "de1.api.radio-browser.info",
            "de2.api.radio-browser.info",
            "nl1.api.radio-browser.info",
            "at1.api.radio-browser.info"));

    private final OkHttpClient http;
    private final DirectoryAccess directory;
    private final List<String> mirrors;
    private final Map<String, String> cache = Collections.synchronizedMap(
            new LinkedHashMap<String, String>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                    return size() > 64;
                }
            });

    public RadioBrowserClient() {
        this(createHttpClient());
    }

    public RadioBrowserClient(OkHttpClient http) {
        this(http, new DirectoryAccess(new MirrorCircuit(), new RequestGate(), 3,
                System::currentTimeMillis), DEFAULT_MIRRORS);
    }

    public RadioBrowserClient(OkHttpClient http, DirectoryAccess directory, List<String> mirrors) {
        this.http = http;
        this.directory = directory;
        this.mirrors = new ArrayList<>(mirrors);
    }

    private static OkHttpClient createHttpClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .callTimeout(25, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build();
    }

    public StationsResult browse(BrowseMode mode, String query) {
        BrowseMode selected = mode == null ? BrowseMode.TOP_CLICK : mode;
        String text = query == null ? "" : query.trim();
        String path;
        Map<String, String> params = new LinkedHashMap<>();
        switch (selected) {
            case TOP_VOTE:
                path = "json/stations/topvote/60";
                break;
            case CHANGED_LATELY:
                path = "json/stations/lastchange/60";
                break;
            case TRENDING:
                path = "json/stations/lastclick/60";
                break;
            case SEARCH:
                path = "json/stations/search";
                if (text.isEmpty()) {
                    params.put("order", "clickcount");
                    params.put("reverse", "true");
                } else {
                    params.put("name", text);
                    params.put("order", "clickcount");
                    params.put("reverse", "true");
                }
                params.put("limit", "60");
                params.put("hidebroken", "true");
                break;
            case COUNTRY:
                path = "json/stations/search";
                params.put("countrycode", text.toUpperCase());
                params.put("order", "clickcount");
                params.put("reverse", "true");
                params.put("limit", "60");
                params.put("hidebroken", "true");
                break;
            case TAG:
                path = "json/stations/search";
                params.put("tagExact", "true");
                params.put("tag", text.toLowerCase());
                params.put("order", "votes");
                params.put("reverse", "true");
                params.put("limit", "40");
                params.put("hidebroken", "true");
                break;
            case TOP_CLICK:
            default:
                path = "json/stations/topclick/60";
                break;
        }
        String key = selected.wireName + "?" + text.toLowerCase();
        String queryString = encode(params);
        final String requestPath = path;
        final String requestQuery = queryString;

        DirectoryAccess.Answer answer = directory.ask(key, mirrors,
                mirror -> askMirror(mirror, requestPath, requestQuery),
                () -> cache.get(key));
        if (answer == null) {
            return new StationsResult(Collections.emptyList(), null, false,
                    "Radio Browser is unreachable right now. Check your connection and try again.");
        }
        String body = answer.getBody();
        if (body == null) {
            return new StationsResult(Collections.emptyList(), answer.getMirror(),
                    answer.isFromCache(), "Radio Browser returned an empty answer.");
        }
        List<DesktopStation> stations = parseStations(body);
        if (!answer.isFromCache()) {
            cache.put(key, body);
        }
        return new StationsResult(stations, answer.getMirror(), answer.isFromCache(), null);
    }

    /**
     * Resolves one station that the user played before but that is not part of
     * the currently loaded browse result. History must not become a dead end
     * merely because a station fell out of the first page of the directory.
     */
    public DesktopStation stationByUuid(String uuid) {
        String id = uuid == null ? "" : uuid.trim();
        if (!id.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) {
            return null;
        }
        final String path = "json/stations/byuuid/" + id;
        String key = "uuid:" + id.toLowerCase();
        DirectoryAccess.Answer answer = directory.ask(key, mirrors,
                mirror -> askMirror(mirror, path, ""),
                () -> cache.get(key));
        if (answer == null || answer.getBody() == null) return null;
        List<DesktopStation> stations = parseStations(answer.getBody());
        if (!answer.isFromCache()) {
            cache.put(key, answer.getBody());
        }
        return stations.isEmpty() ? null : stations.get(0);
    }

    public static final class StatisticsResult {
        public final List<String[]> rows;
        public final String mirror;
        public final String error;

        StatisticsResult(List<String[]> rows, String mirror, String error) {
            this.rows = rows;
            this.mirror = mirror;
            this.error = error;
        }
    }

    /**
     * The community directory's own statistics ({@code json/stats}), as the
     * Statistics screen of RadioDroid shows them: every top-level name and
     * value of the answer, in the order the server wrote them.
     */
    public StatisticsResult statistics() {
        DirectoryAccess.Answer answer = directory.ask("stats", mirrors,
                mirror -> askMirror(mirror, "json/stats", ""),
                () -> null);
        if (answer == null || answer.getBody() == null) {
            return new StatisticsResult(Collections.<String[]>emptyList(), null,
                    "Radio Browser is unreachable right now. Check your connection and try again.");
        }
        List<String[]> rows = new ArrayList<>();
        try {
            JSONObject object = new JSONObject(answer.getBody());
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = object.opt(key);
                rows.add(new String[]{key, value == null ? "" : String.valueOf(value)});
            }
        } catch (Exception invalid) {
            return new StatisticsResult(Collections.<String[]>emptyList(), answer.getMirror(),
                    "Radio Browser returned an invalid answer.");
        }
        return new StatisticsResult(rows, answer.getMirror(), null);
    }

    private DirectoryAccess.Result askMirror(String mirror, String path, String query) throws Exception {
        String url = "https://" + mirror + "/" + path + (query.isEmpty() ? "" : "?" + query);
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "RadioDroidDesktop/1.0")
                .header("Accept", "application/json")
                .get()
                .build();
        try (Response response = http.newCall(request).execute()) {
            int code = response.code();
            if (code == 429 || code >= 500) {
                return new DirectoryAccess.Result(null, true);
            }
            if (!response.isSuccessful() || response.body() == null) {
                return new DirectoryAccess.Result("[]", false);
            }
            String body = response.body().string();
            if (body == null || body.trim().isEmpty()) {
                return new DirectoryAccess.Result("[]", false);
            }
            return new DirectoryAccess.Result(body, false);
        } catch (IOException failure) {
            return new DirectoryAccess.Result(null, true);
        }
    }

    public static List<DesktopStation> parseStations(String json) {
        List<DesktopStation> result = new ArrayList<>();
        if (json == null) return result;
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) continue;
                DesktopStation station = DesktopStation.fromJson(object);
                if (station.getName().isEmpty() || station.getPlaybackUrl().isEmpty()) continue;
                result.add(station);
            }
        } catch (Exception invalidJson) {
            // The caller gets an empty list instead of a broken screen.
        }
        return result;
    }

    private static String encode(Map<String, String> params) {
        if (params.isEmpty()) return "";
        HttpUrl.Builder builder = HttpUrl.parse("https://example.invalid/").newBuilder();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            builder.addQueryParameter(entry.getKey(), entry.getValue());
        }
        String query = builder.build().encodedQuery();
        return query == null ? "" : query;
    }
}
