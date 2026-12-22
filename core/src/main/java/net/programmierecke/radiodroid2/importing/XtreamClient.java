/*
 * Ported from RadioDroid (radiodroid-modern) importing/XtreamClient.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains
 * annotations; the endpoints, the account validation and the stream
 * address rules are unchanged.
 */
package net.programmierecke.radiodroid2.importing;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Talks to an Xtream Codes server.
 *
 * <p>The server offers the list of the live channels, the categories they
 * belong to and the address of every stream. Only the live channels are
 * used, because the app is a radio player.</p>
 */
public class XtreamClient {

    /** The categories of the channels of the account. */
    public static class Category {
        public final String id;
        public final String name;

        public Category(@NotNull String id, @NotNull String name) {
            this.id = id;
            this.name = name;
        }

        @NotNull
        @Override
        public String toString() {
            return name;
        }
    }

    private final OkHttpClient httpClient;
    private final XtreamCredentials credentials;
    private final List<String> allowedFormats = new ArrayList<>();

    public XtreamClient(@NotNull OkHttpClient httpClient, @NotNull XtreamCredentials credentials) {
        this.httpClient = httpClient;
        this.credentials = credentials;
    }

    /**
     * Checks the address and the account.
     *
     * @return true when the server accepted the account.
     * @throws IOException when the server cannot be reached or answers wrong.
     */
    public boolean authenticate() throws IOException {
        String response = get(null);
        if (response == null) {
            return false;
        }

        try {
            JSONObject root = new JSONObject(response);
            JSONObject userInfo = root.optJSONObject("user_info");
            if (userInfo != null) {
                allowedFormats.clear();
                JSONArray formats = userInfo.optJSONArray("allowed_output_formats");
                if (formats != null) {
                    for (int i = 0; i < formats.length(); i++) allowedFormats.add(formats.optString(i, ""));
                }
                if (userInfo.has("auth")) {
                    return userInfo.optInt("auth", 0) == 1
                            && "Active".equalsIgnoreCase(userInfo.optString("status", "Active"));
                }
                // Some servers do not write the auth flag, but they do write
                // the name of the account.
                throw new XtreamException(XtreamException.Kind.RESPONSE, 0);
            }
            // Some servers answer with an empty object when the account is
            // wrong. A list means that the server answered without asking
            // for the account, which is not what we expect here.
            throw new XtreamException(XtreamException.Kind.RESPONSE, 0);
        } catch (JSONException e) {
            throw new XtreamException(XtreamException.Kind.RESPONSE, 0);
        }
    }

    /**
     * The categories of the live channels.
     *
     * @return the categories, or an empty list when there are none.
     * @throws IOException when the server cannot be reached or answers wrong.
     */
    @NotNull
    public List<Category> getCategories() throws IOException {
        List<Category> categories = new ArrayList<>();

        String response = get("get_live_categories");
        if (response == null) {
            return categories;
        }

        try {
            JSONArray array = new JSONArray(response);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String id = item.optString("category_id", "");
                String name = item.optString("category_name", "");
                if (!name.isEmpty()) {
                    categories.add(new Category(id, name));
                }
            }
        } catch (JSONException e) {
            throw new XtreamException(XtreamException.Kind.RESPONSE, 0);
        }

        return categories;
    }

    /**
     * The live channels of the account.
     *
     * @param categoryId the category to ask for, or {@code null} for all of
     *                   them.
     * @return the channels.
     * @throws IOException when the server cannot be reached or answers wrong.
     */
    @NotNull
    public List<ImportStation> getLiveStreams(@Nullable String categoryId) throws IOException {
        List<ImportStation> stations = new ArrayList<>();

        String response = get("get_live_streams", categoryId);
        if (response == null) {
            return stations;
        }

        try {
            JSONArray array = new JSONArray(response);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                ImportStation station = toStation(item);
                if (station != null) {
                    stations.add(station);
                }
            }
        } catch (JSONException e) {
            throw new XtreamException(XtreamException.Kind.RESPONSE, 0);
        }

        return stations;
    }

    /** Category labels are optional enrichment; their endpoint must not hide a valid catalogue. */
    @NotNull
    public List<ImportStation> getLiveCatalog() throws IOException {
        List<ImportStation> stations = getLiveStreams(null);
        List<Category> categories;
        try {
            categories = getCategories();
        } catch (IOException unavailableLabels) {
            categories = new ArrayList<>();
        }
        for (ImportStation station : stations) {
            for (Category category : categories) {
                if (category.id.equals(station.group)) {
                    station.group = category.name;
                    break;
                }
            }
        }
        return stations;
    }

    /**
     * Turns one channel of the server into a station.
     */
    @Nullable
    private ImportStation toStation(@NotNull JSONObject item) {
        String streamId = item.optString("stream_id", "");
        if (streamId.isEmpty()) {
            return null;
        }

        ImportStation station = new ImportStation();
        station.name = item.optString("name", "");
        station.group = item.optString("category_name", "");
        station.logoUrl = item.optString("stream_icon", "");
        station.channelId = streamId;
        // The identifier of the stream only means something at this server.
        // It is not the identifier of a channel at the xmplaylist service and
        // must never be written into that field.
        station.xtreamStreamId = item.optString("stream_id", "");
        station.xtreamBaseUrl = credentials.baseUrl;
        station.bitrate = item.optInt("bitrate", 0);

        String extension = XtreamOutputFormat.choose(item.optString("container_extension", ""), allowedFormats);
        String directSource = item.optString("direct_source", "");
        if (!directSource.isEmpty()) {
            station.streamUrl = directSource;
        } else {
            station.streamUrl = credentials.getLiveStreamUrl(streamId, extension);
        }
        station.hls = M3uImportParser.isHlsUrl(station.streamUrl);

        // The name of the group is not always written. The id of the
        // category is, so it is used as a second name.
        if (station.group.isEmpty()) {
            String categoryId = item.optString("category_id", "");
            if (!categoryId.isEmpty()) {
                station.group = categoryId;
            }
        }

        station.ensureUuid();
        return station;
    }

    /**
     * Performs a call of the API.
     *
     * @param action the action to call, or {@code null} for the information
     *               about the account.
     * @return the answer of the server, or {@code null} when the call
     *         failed.
     */
    @Nullable
    private String get(@Nullable String action) throws IOException {
        return get(action, null);
    }

    /**
     * Performs a call of the API.
     *
     * @param action     the action to call, or {@code null} for the
     *                   information about the account.
     * @param categoryId the category to ask for, may be {@code null}.
     * @return the answer of the server, or {@code null} when the call
     *         failed.
     */
    @Nullable
    private String get(@Nullable String action, @Nullable String categoryId) throws IOException {
        if (!credentials.isComplete()) {
            return null;
        }

        HttpUrl apiUrl = HttpUrl.parse(credentials.getPlayerApiUrl());
        if (apiUrl == null) throw new XtreamException(XtreamException.Kind.RESPONSE, 0);
        HttpUrl.Builder urlBuilder = apiUrl.newBuilder();
        urlBuilder.addQueryParameter("username", credentials.username);
        urlBuilder.addQueryParameter("password", credentials.password);
        if (action != null) {
            urlBuilder.addQueryParameter("action", action);
        }
        if (categoryId != null && !categoryId.isEmpty()) {
            urlBuilder.addQueryParameter("category_id", categoryId);
        }

        Request request = new Request.Builder()
                .url(urlBuilder.build())
                .header("Accept", "application/json")
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                throw new XtreamException(XtreamException.Kind.HTTP, response.code());
            }
            return body.string();
        } catch (XtreamException e) {
            throw e;
        } catch (IOException e) {
            throw new XtreamException(XtreamException.Kind.NETWORK, 0);
        }
    }

    /**
     * A client that does not wait for ever, so a wrong address does not
     * freeze the import.
     */
    @NotNull
    public static OkHttpClient withTimeouts(@NotNull OkHttpClient client) {
        return client.newBuilder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .callTimeout(60, TimeUnit.SECONDS)
                .build();
    }
}
