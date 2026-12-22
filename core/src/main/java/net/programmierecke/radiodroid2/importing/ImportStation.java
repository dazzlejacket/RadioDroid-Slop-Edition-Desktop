/*
 * Ported from RadioDroid (radiodroid-modern) importing/ImportStation.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.importing;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A station that was read from a playlist or from a provider.
 *
 * <p>The class is a plain data holder without any Android dependency, so the
 * parser that produces it can be tested in a unit test.</p>
 */
public class ImportStation {

    /** The name that is shown to the user. */
    public String name = "";

    /** The address of the stream. */
    public String streamUrl = "";

    /** The group the station was in, or an empty string. */
    public String group = "";

    /** The address of the logo of the station, or an empty string. */
    public String logoUrl = "";

    /** The country of the station, or an empty string. */
    public String country = "";

    /** The language of the station, or an empty string. */
    public String language = "";

    /** The genres of the station, comma separated. */
    public String tags = "";

    /** The bitrate in kbps, or 0 when it is unknown. */
    public int bitrate;

    /** The codec of the stream, or an empty string. */
    public String codec = "";

    /** The user agent that the stream wants, or an empty string. */
    public String userAgent = "";

    /** True when the stream is an HLS stream. */
    public boolean hls;

    /** The identifier of the channel at the provider, or an empty string. */
    public String channelId = "";

    /**
     * The identifier of the channel at the xmplaylist service.
     *
     * <p>The identifier comes from the playlist alone - from its
     * {@code tvg-id} attribute or from an {@code x-siriusxm-id} or
     * {@code xmplaylist-id} attribute. The identifier of a stream at an
     * Xtream Codes server is a different thing and never belongs here, it
     * has its own field.</p>
     */
    public String xmPlaylistChannelId = "";

    /**
     * The number of the channel of the station, for example "22" for
     * Pearl Jam Radio.
     *
     * <p>The number belongs to the channel and not to the stream
     * at the provider of the station.</p>
     */
    public String xmPlaylistChannelNumber = "";

    /**
     * The identifier of the stream at the provider of an Xtream Codes
     * server.
     *
     * <p>The identifier is the {@code stream_id} of the server. It only means
     * something at that server, so it must never be used as the identifier of
     * a channel at the xmplaylist service.</p>
     */
    public String xtreamStreamId = "";

    /** Provider namespace used only while importing, never an account credential. */
    public String xtreamBaseUrl = "";

    /** The uuid of the station in the radio browser, or an empty string. */
    public String radioBrowserUuid = "";

    /**
     * The uuid that identifies the station inside the app.
     *
     * <p>Imported stations are not in the radio browser, so they get a uuid
     * of their own. The uuid is stable, so the same station that is imported
     * twice is not added twice.</p>
     */
    public String stationUuid = "";

    /** A catalogue that omits metadata identity must not erase a previously resolved channel. */
    public void preserveMissingChannelIdentity(String channelId, String channelNumber) {
        if (xmPlaylistChannelId.isEmpty() && channelId != null) xmPlaylistChannelId = channelId;
        if (xmPlaylistChannelNumber.isEmpty() && channelNumber != null) xmPlaylistChannelNumber = channelNumber;
    }

    /** Whether the user picked this station in the import preview. */
    public boolean selected = true;

    /**
     * The key that identifies the station.
     *
     * <p>Two entries with the same key are the same station, even when they
     * were written with a different name.</p>
     */
    @NotNull
    public String getKey() {
        if (!stationUuid.isEmpty()) {
            return stationUuid;
        }
        return streamUrl.trim().toLowerCase(Locale.US);
    }

    /**
     * Makes sure that the station has a uuid.
     *
     * <p>The uuid is derived from the stream address, so importing the same
     * playlist twice does not create the station twice.</p>
     */
    public void ensureUuid() {
        if (!stationUuid.isEmpty()) {
            return;
        }
        String providerUuid = XtreamIdentity.uuid(xtreamBaseUrl, xtreamStreamId);
        if (!providerUuid.isEmpty()) {
            stationUuid = providerUuid;
            return;
        }
        stationUuid = java.util.UUID.nameUUIDFromBytes(("radiodroid-import:"
                + streamUrl.trim().toLowerCase(Locale.US)).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }

    /**
     * The name that is shown, with a fallback for the entries that have no
     * name at all.
     */
    @NotNull
    public String getDisplayName() {
        if (name != null && !name.trim().isEmpty()) {
            return name.trim();
        }
        if (streamUrl != null && !streamUrl.trim().isEmpty()) {
            return streamUrl.trim();
        }
        return "?";
    }

    /**
     * The information that is shown under the name.
     */
    @NotNull
    public String getDetails() {
        StringBuilder builder = new StringBuilder();
        if (group != null && !group.trim().isEmpty()) {
            builder.append(group.trim());
        }
        if (bitrate > 0) {
            if (builder.length() > 0) {
                builder.append(" | ");
            }
            builder.append(bitrate).append(" kbps");
        }
        if (codec != null && !codec.trim().isEmpty()) {
            if (builder.length() > 0) {
                builder.append(" | ");
            }
            builder.append(codec.trim());
        }
        if (hls) {
            if (builder.length() > 0) {
                builder.append(" | ");
            }
            builder.append("HLS");
        }
        return builder.toString();
    }

    /**
     * The extra fields of the entry, as they were written in the playlist.
     */
    @NotNull
    public Map<String, String> getAttributes() {
        Map<String, String> attributes = new LinkedHashMap<>();
        if (logoUrl != null && !logoUrl.isEmpty()) {
            attributes.put("tvg-logo", logoUrl);
        }
        if (group != null && !group.isEmpty()) {
            attributes.put("group-title", group);
        }
        if (xmPlaylistChannelId != null && !xmPlaylistChannelId.isEmpty()) {
            attributes.put("tvg-id", xmPlaylistChannelId);
        }
        if (xmPlaylistChannelNumber != null && !xmPlaylistChannelNumber.isEmpty()) {
            attributes.put("tvg-channel-number", xmPlaylistChannelNumber);
        }
        return attributes;
    }

    /**
     * Whether the station can be played by the app.
     *
     * <p>A station without an address can not be played, and an address that
     * the app does not know how to open can not be played either. Such a
     * station is left out of the import.</p>
     */
    public boolean isUsable() {
        String address = streamUrl == null ? "" : streamUrl.trim();
        if (address.isEmpty()) {
            return false;
        }
        String lower = address.toLowerCase(Locale.US);
        return lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("rtsp://") || lower.startsWith("rtmp://")
                || lower.startsWith("rtmps://") || lower.startsWith("udp://")
                || lower.startsWith("mms://");
    }

    @Override
    public boolean equals(@Nullable Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ImportStation)) {
            return false;
        }
        return getKey().equals(((ImportStation) other).getKey());
    }

    @Override
    public int hashCode() {
        return getKey().hashCode();
    }
}
