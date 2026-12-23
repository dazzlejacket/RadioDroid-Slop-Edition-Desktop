/*
 * Ported from RadioDroid (radiodroid-modern) app/src/main/java/
 * net/programmierecke/radiodroid2/archives — the Archives feature of
 * 2026-12-22. Upstream project: https://github.com/morckx/RadioDroid
 * (GPL-3.0). Desktop adaptation: no Android dependency; the request and
 * parsing logic is shared word for word with the Android build.
 */
package net.programmierecke.radiodroid2.archives;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * The tracklist of a historical broadcast, and the song that is heard at a
 * moment of the audio.
 *
 * <p>Only the entries with a real timestamp place a song in the audio; the
 * others are read, never jumped to. The song at a moment is the last entry
 * whose moment lies at or before it — plain logic without Android, so that
 * it is checked in a unit test.</p>
 */
public final class ArchiveTracklist {

    private ArchiveTracklist() {
    }

    /** The song that is heard at a moment of the audio, or {@code null}. */
    @Nullable
    public static ArchiveTrack entryAt(@NotNull List<ArchiveTrack> tracks, long positionMs) {
        ArchiveTrack heard = null;
        for (ArchiveTrack track : tracks) {
            if (track.offsetSeconds == null) {
                continue;
            }
            if (track.offsetSeconds * 1000L <= positionMs) {
                heard = track;
            } else {
                break;
            }
        }
        return heard;
    }

    /** True when every entry of the list carries a timestamp. */
    public static boolean allEntriesHaveOffsets(@NotNull List<ArchiveTrack> tracks) {
        for (ArchiveTrack track : tracks) {
            if (!track.hasOffset()) {
                return false;
            }
        }
        return !tracks.isEmpty();
    }

    /** The moment as the user reads it: minutes and seconds, hours when they are needed. */
    @NotNull
    public static String formatTheTime(long millis) {
        long total = Math.max(0L, millis) / 1000L;
        long hours = total / 3600L;
        long minutes = (total % 3600L) / 60L;
        long seconds = total % 60L;
        if (hours > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }
}
