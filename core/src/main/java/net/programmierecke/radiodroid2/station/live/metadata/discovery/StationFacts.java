/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/StationFacts.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * no Android framework dependency. Parsing rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

import okhttp3.HttpUrl;

/**
 * What the app knows about the station that it is listening to.
 *
 * <p>The three facts are the seed of every search for a name of a track: the
 * address of the stream, the address of the site of the station and the name
 * of the station. The directory of the stations gives all three, so the app
 * does not need a list of stations of its own.</p>
 *
 * <p>Plain Java without an Android dependency, so that it can be checked in a
 * unit test.</p>
 */
public final class StationFacts {

    /** The address of the stream that the app listens to, may be null. */
    @Nullable
    public final HttpUrl streamUrl;

    /** The address of the site of the station, may be null. */
    @Nullable
    public final HttpUrl homePageUrl;

    /** The name of the station, may be empty. */
    @NotNull
    public final String name;

    /**
     * The facts of a station.
     *
     * @param streamUrl   the address of the stream, may be null
     * @param homePageUrl the address of the site of the station, may be null
     * @param name        the name of the station, may be null
     */
    public StationFacts(@Nullable HttpUrl streamUrl, @Nullable HttpUrl homePageUrl, @Nullable String name) {
        this.streamUrl = streamUrl;
        this.homePageUrl = homePageUrl;
        this.name = name == null ? "" : name.trim();
    }

    /**
     * Whether the facts are enough to look for a source.
     *
     * @return true when the address of the stream is known.
     */
    public boolean isUsable() {
        return streamUrl != null;
    }

    /**
     * The small words of the name of the station.
     *
     * <p>They are used to tell whether a page of the station talks about the
     * station. The words that every radio station has, like "radio", "fm" or
     * "live", are left out, because they say nothing about the station
     * itself.</p>
     *
     * @return the small words of the name, in lower case.
     */
    @NotNull
    public String getNameTokens() {
        StringBuilder out = new StringBuilder();
        String lower = name.toLowerCase(Locale.ROOT);
        for (String token : lower.split("[^\\p{L}\\p{N}]+")) {
            if (token.length() < 3 || isCommonWord(token)) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(token);
        }
        return out.toString();
    }

    private static boolean isCommonWord(String token) {
        return token.equals("radio") || token.equals("fm") || token.equals("am")
                || token.equals("live") || token.equals("stream") || token.equals("online")
                || token.equals("the") || token.equals("and") || token.equals("de") || token.equals("del")
                || token.equals("la") || token.equals("el") || token.equals("los") || token.equals("las")
                || token.equals("hd") || token.equals("tv") || token.equals("www") || token.equals("com")
                || token.equals("net") || token.equals("org") || token.equals("http") || token.equals("https")
                || token.equals("stations") || token.equals("station") || token.equals("mhz")
                || token.equals("estacion") || token.equals("emisora");
    }
}
