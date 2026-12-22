/*
 * Ported from RadioDroid (radiodroid-modern) recording/RecordingSideCar.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording;

import org.jetbrains.annotations.NotNull;

/** The text list of the songs written beside a recording. */
public final class RecordingSideCar {
    public static final String MIME_TYPE = "text/plain";
    public static final String EXTENSION = ".cue.txt";

    private RecordingSideCar() {
    }

    @NotNull
    public static String fileNameFor(@NotNull String recordingName) {
        if (recordingName.endsWith(EXTENSION)) {
            return recordingName;
        }
        if (recordingName.endsWith(".cue")) {
            return recordingName + ".txt";
        }
        return recordingName + EXTENSION;
    }
}
