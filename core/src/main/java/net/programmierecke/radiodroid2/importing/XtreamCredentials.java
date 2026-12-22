/*
 * Ported from RadioDroid (radiodroid-modern) importing/XtreamCredentials.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains
 * annotations; the normalization rules are unchanged.
 */
package net.programmierecke.radiodroid2.importing;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.util.Locale;

/**
 * The address and the account of an Xtream Codes server.
 *
 * <p>The address is written in many ways - with or without a trailing
 * slash, with or without {@code get.php} or {@code player_api.php} at the
 * end - so it is brought into one shape here:</p>
 *
 * <pre>
 * http://panel.example.com:8080/get.php
 * http://panel.example.com:8080/player_api.php
 * http://panel.example.com:8080
 * </pre>
 *
 * <p>all become {@code http://panel.example.com:8080}.</p>
 *
 * <p>The class has no platform dependency, so the normalisation can be tested
 * in a unit test.</p>
 */
public final class XtreamCredentials {

    /** The address of the server, without a trailing slash. */
    public final String baseUrl;

    /** The name of the account. */
    public final String username;

    /** The password of the account. */
    public final String password;

    public XtreamCredentials(@Nullable String baseUrl, @Nullable String username, @Nullable String password) {
        this.baseUrl = normalizeBaseUrl(baseUrl);
        this.username = username == null ? "" : username.trim();
        this.password = password == null ? "" : password;
    }

    /**
     * Brings an address into the shape the client expects.
     *
     * @return the address without a trailing slash and without the name of
     *         the script, or an empty string when the address is not usable.
     */
    @NotNull
    public static String normalizeBaseUrl(@Nullable String url) {
        if (url == null) {
            return "";
        }

        String result = url.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        int query = result.indexOf('?');
        if (query >= 0) result = result.substring(0, query);
        int fragment = result.indexOf('#');
        if (fragment >= 0) result = result.substring(0, fragment);
        if (result.isEmpty()) {
            return "";
        }

        String schemeCheck = result.toLowerCase(Locale.US);
        if (schemeCheck.contains("://") && !schemeCheck.startsWith("http://")
                && !schemeCheck.startsWith("https://")) return "";

        // The trailing slashes are removed first, so that an address that
        // was written as ".../get.php/" is recognised as well.
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }

        // A user often pastes the address with the name of the script.
        String lower = result.toLowerCase(Locale.US);
        if (lower.endsWith("/get.php")) {
            result = result.substring(0, result.length() - "/get.php".length());
        } else if (lower.endsWith("/player_api.php")) {
            result = result.substring(0, result.length() - "/player_api.php".length());
        } else if (lower.endsWith("/panel_api.php")) {
            result = result.substring(0, result.length() - "/panel_api.php".length());
        }

        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }

        if (!result.isEmpty() && !schemeCheck.startsWith("http://") && !schemeCheck.startsWith("https://")) {
            result = "http://" + result;
        }

        try {
            URI parsed = new URI(result);
            if (parsed.getHost() == null || parsed.getUserInfo() != null
                    || !("http".equalsIgnoreCase(parsed.getScheme())
                    || "https".equalsIgnoreCase(parsed.getScheme()))) return "";
        } catch (URISyntaxException e) {
            return "";
        }
        return result;
    }

    /** Whether the address and the account are complete enough for a call. */
    public boolean isComplete() {
        return !baseUrl.isEmpty() && !username.isEmpty() && !password.isEmpty();
    }

    /** The address of the API script. */
    @NotNull
    public String getPlayerApiUrl() {
        return baseUrl + "/player_api.php";
    }

    /**
     * The address of a live stream.
     *
     * @param streamId  the identifier of the channel.
     * @param extension the file extension of the stream, e.g. {@code ts}.
     */
    @NotNull
    public String getLiveStreamUrl(@NotNull String streamId, @Nullable String extension) {
        String ext = (extension == null || extension.trim().isEmpty()) ? "ts" : extension.trim().toLowerCase(Locale.US);
        if (!ext.startsWith(".")) {
            ext = "." + ext;
        }
        return baseUrl + "/live/" + encodeSegment(username) + "/" + encodeSegment(password) + "/"
                + encodeSegment(streamId) + ext;
    }

    private static String encodeSegment(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
