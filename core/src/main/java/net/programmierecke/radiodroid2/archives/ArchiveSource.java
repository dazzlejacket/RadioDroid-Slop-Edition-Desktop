/*
 * Ported from RadioDroid (radiodroid-modern) app/src/main/java/
 * net/programmierecke/radiodroid2/archives — the Archives feature of
 * 2026-12-22. Upstream project: https://github.com/morckx/RadioDroid
 * (GPL-3.0). Desktop adaptation: no Android dependency; the request and
 * parsing logic is shared word for word with the Android build.
 */
package net.programmierecke.radiodroid2.archives;

/** Where a historical broadcast came from. */
public enum ArchiveSource {
    /** A recording of a station on archive.org. */
    INTERNET_ARCHIVE("internet-archive"),
    /** The own archive of the station at wfmu.org. */
    WFMU("wfmu"),
    /** The streaming archive of KEXP. */
    KEXP("kexp"),
    /** The two-week rewind archive of KOOP. */
    KOOP("koop"),
    /** The two-week stream archive of WWOZ. */
    WWOZ("wwoz"),
    /** The podcast feed of KVRX. */
    KVRX("kvrx"),
    /** The podcast feeds of 89.3 The Current. */
    THE_CURRENT("the-current");

    /** The stable name of the source, used in saved rows. */
    public final String key;

    ArchiveSource(String key) {
        this.key = key;
    }

    /** Whether the source publishes podcast episodes rather than full broadcast recordings. */
    public boolean isPodcast() {
        return this == KVRX || this == THE_CURRENT;
    }

    /** The source that goes by that stable name, or {@code null}. */
    public static ArchiveSource byKey(String key) {
        for (ArchiveSource source : values()) {
            if (source.key.equals(key)) {
                return source;
            }
        }
        return null;
    }
}
