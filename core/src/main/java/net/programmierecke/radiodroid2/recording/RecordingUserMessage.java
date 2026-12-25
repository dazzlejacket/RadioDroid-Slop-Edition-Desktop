/*
 * Listener-facing recording errors for RadioDroid Desktop.
 * GPL-3.0. See LICENCE.
 */
package net.programmierecke.radiodroid2.recording;

import java.util.Locale;

/**
 * Reduces recorder diagnostics to the problem a listener can act on.
 *
 * <p>The recorder itself may report protocol details or, in an unexpected
 * failure, an exception class. Those details belong in the diagnostic log,
 * not beside a recording in the library.</p>
 */
public final class RecordingUserMessage {

    private RecordingUserMessage() {
    }

    public static String of(String detail) {
        if (detail == null || detail.trim().isEmpty()) {
            return "Recording finished";
        }
        String text = detail.trim();
        String lower = text.toLowerCase(Locale.US);
        if (lower.contains("stopped by user")) {
            return "Recording stopped";
        }
        if (lower.contains("recordings folder could not be created")) {
            return "The recording folder is not available.";
        }
        if (lower.contains("no audio")) {
            return "No audio was saved.";
        }
        if (lower.contains("encrypted")) {
            return "This stream is protected and cannot be recorded.";
        }
        if (lower.contains("unreachable") || lower.contains("could not be read")
                || lower.contains("could not reach") || lower.contains("could not be reached")
                || lower.contains("refused") || lower.contains("connection")) {
            return "The stream could not be reached.";
        }
        if (lower.contains("stream ended") || lower.contains("playlist ended")) {
            return "The stream ended before the recording finished.";
        }
        if (lower.contains("hls") || lower.contains("playlist") || lower.contains("segment")
                || lower.contains("format") || lower.contains("container")) {
            return "This stream format cannot be recorded.";
        }
        if (lower.matches("^[a-z0-9_.$]*(exception|error)(:.*|$)")) {
            return "The recording stopped unexpectedly.";
        }
        return text;
    }
}
