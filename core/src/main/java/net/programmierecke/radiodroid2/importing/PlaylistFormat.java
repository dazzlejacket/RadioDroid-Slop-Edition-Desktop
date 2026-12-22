/*
 * Ported from RadioDroid (radiodroid-modern) importing/PlaylistFormat.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.importing;

import org.jetbrains.annotations.NotNull;

/**
 * The formats a playlist of stations can be written in.
 *
 * <p>The import does not ask the user for the format of the file. The
 * format is found out by looking at the content of the file, because the
 * name of a file says nothing about its content - a playlist that was
 * downloaded is often called "playlist" or "stations".</p>
 *
 * <p>The key of a format is a short, stable name in lower case. It is used
 * in the log and in the user interface, so it must not change from one
 * release to the next.</p>
 */
public enum PlaylistFormat {

    /** The extended M3U format, the one that most radio stations use. */
    M3U("m3u"),

    /** The PLS format of Shoutcast. */
    PLS("pls"),

    /** The OPML format of the directories of podcasts. */
    OPML("opml"),

    /** A JSON list of stations, the shape of the radio browser. */
    JSON("json"),

    /** The format could not be found out. */
    UNKNOWN("unknown");

    /** The stable name of the format in lower case. */
    private final String key;

    PlaylistFormat(String key) {
        this.key = key;
    }

    /**
     * The name of the format that is written in the log and shown to the
     * user.
     *
     * <p>The name never changes, so a log of an older release can still be
     * read.</p>
     *
     * @return the key of the format, for example "m3u".
     */
    @NotNull
    public String getKey() {
        return key;
    }
}
