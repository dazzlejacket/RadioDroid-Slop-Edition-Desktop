package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/**
 * A radio station supplied by a scalable catalog discovery provider.
 * Plain Java with zero Android dependencies.
 */
public final class CatalogStation {

    @NotNull public final String id;
    @NotNull public final String providerId;
    @NotNull public final String networkId;
    @NotNull public final String networkName;
    @NotNull public final String collectionId;
    @NotNull public final String collectionName;
    @NotNull public final String name;
    @NotNull public final String streamUrl;
    @NotNull public final String homePageUrl;
    @NotNull public final String iconUrl;
    @NotNull public final String artist;
    @NotNull public final String decade;
    @NotNull public final String tags;
    @NotNull public final String country;
    @NotNull public final String countryCode;
    @NotNull public final String language;
    @NotNull public final String codec;
    public final int bitrate;
    public final boolean hls;
    @NotNull public final String description;

    public CatalogStation(@NotNull String id,
                          @NotNull String providerId,
                          @NotNull String networkId,
                          @NotNull String networkName,
                          @NotNull String collectionId,
                          @NotNull String collectionName,
                          @NotNull String name,
                          @NotNull String streamUrl,
                          @NotNull String homePageUrl,
                          @NotNull String iconUrl,
                          @NotNull String artist,
                          @NotNull String decade,
                          @NotNull String tags,
                          @NotNull String country,
                          @NotNull String countryCode,
                          @NotNull String language,
                          @NotNull String codec,
                          int bitrate,
                          boolean hls,
                          @NotNull String description) {
        this.id = safe(id);
        this.providerId = safe(providerId);
        this.networkId = safe(networkId);
        this.networkName = safe(networkName);
        this.collectionId = safe(collectionId);
        this.collectionName = safe(collectionName);
        this.name = safe(name);
        this.streamUrl = safe(streamUrl);
        this.homePageUrl = safe(homePageUrl);
        this.iconUrl = safe(iconUrl);
        this.artist = safe(artist);
        this.decade = safe(decade);
        this.tags = safe(tags);
        this.country = safe(country);
        this.countryCode = safe(countryCode).toUpperCase(Locale.ROOT);
        this.language = safe(language).toLowerCase(Locale.ROOT);
        this.codec = safe(codec).toUpperCase(Locale.ROOT);
        this.bitrate = Math.max(0, bitrate);
        this.hls = hls;
        this.description = safe(description);
    }

    @NotNull
    public static String stableUuid(@NotNull String providerId, @NotNull String key) {
        String seed = "radiodroid:catalog:" + safe(providerId) + ":" + safe(key);
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString();
    }

    @NotNull
    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("providerId", providerId);
        obj.put("networkId", networkId);
        obj.put("networkName", networkName);
        obj.put("collectionId", collectionId);
        obj.put("collectionName", collectionName);
        obj.put("name", name);
        obj.put("streamUrl", streamUrl);
        obj.put("homePageUrl", homePageUrl);
        obj.put("iconUrl", iconUrl);
        obj.put("artist", artist);
        obj.put("decade", decade);
        obj.put("tags", tags);
        obj.put("country", country);
        obj.put("countryCode", countryCode);
        obj.put("language", language);
        obj.put("codec", codec);
        obj.put("bitrate", bitrate);
        obj.put("hls", hls);
        obj.put("description", description);
        return obj;
    }

    @Nullable
    public static CatalogStation fromJson(@Nullable JSONObject obj) {
        if (obj == null) return null;
        String name = obj.optString("name", "").trim();
        String streamUrl = obj.optString("streamUrl", "").trim();
        if (name.isEmpty() || streamUrl.isEmpty()) return null;
        String providerId = obj.optString("providerId", "").trim();
        String id = obj.optString("id", "").trim();
        if (id.isEmpty()) id = stableUuid(providerId, streamUrl);
        return new CatalogStation(
                id, providerId, obj.optString("networkId", providerId),
                obj.optString("networkName", ""), obj.optString("collectionId", ""),
                obj.optString("collectionName", ""), name, streamUrl,
                obj.optString("homePageUrl", ""), obj.optString("iconUrl", ""),
                obj.optString("artist", ""), obj.optString("decade", ""),
                obj.optString("tags", ""), obj.optString("country", ""),
                obj.optString("countryCode", ""), obj.optString("language", ""),
                obj.optString("codec", ""), obj.optInt("bitrate", 0),
                obj.optBoolean("hls", false), obj.optString("description", "")
        );
    }

    public int metadataScore() {
        int score = 0;
        if (!iconUrl.isEmpty()) score += 20;
        if (!homePageUrl.isEmpty()) score += 10;
        if (!tags.isEmpty()) score += 10;
        if (!countryCode.isEmpty()) score += 5;
        if (!artist.isEmpty()) score += 5;
        if (!decade.isEmpty()) score += 5;
        if (bitrate >= 192) score += 15;
        else if (bitrate >= 128) score += 10;
        else if (bitrate > 0) score += 5;
        if ("FLAC".equalsIgnoreCase(codec)) score += 15;
        if (streamUrl.startsWith("https://")) score += 5;
        return score;
    }

    @NotNull
    private static String safe(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
