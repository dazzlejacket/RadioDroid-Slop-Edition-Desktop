package net.programmierecke.radiodroid2.archives;

import java.util.Locale;

/** Formats the length of a finite recording without making minutes look like seconds. */
public final class ArchiveDurationFormat {
    private ArchiveDurationFormat() {
    }

    /** The media-style length: m:ss under one hour, h:mm:ss above it. */
    public static String mediaLabel(long seconds) {
        long total = Math.max(0L, seconds);
        long hours = total / 3600L;
        long minutes = (total % 3600L) / 60L;
        long rest = total % 60L;
        if (hours > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest);
        }
        return String.format(Locale.US, "%d:%02d", minutes, rest);
    }
}
