package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class RecordingUserMessageTest {

    @Test
    void exceptionClassesStayOutOfTheLibrary() {
        String shown = RecordingUserMessage.of("SocketTimeoutException: timeout after 10s");

        assertEquals("The recording stopped unexpectedly.", shown);
        assertFalse(shown.contains("SocketTimeoutException"));
    }

    @Test
    void protocolDetailsBecomeUnderstandable() {
        assertEquals("This stream format cannot be recorded.",
                RecordingUserMessage.of("The HLS playlist could not be parsed"));
        assertEquals("This stream is protected and cannot be recorded.",
                RecordingUserMessage.of("This HLS stream is encrypted; recording it is not supported"));
    }

    @Test
    void networkFailuresDoNotCarryHttpDetails() {
        assertEquals("The stream could not be reached.",
                RecordingUserMessage.of("The stream could not be reached"));
    }

    @Test
    void ordinaryOutcomesStayClear() {
        assertEquals("Recording stopped", RecordingUserMessage.of("Stopped by user"));
        assertEquals("No audio was saved.", RecordingUserMessage.of("No audio was saved"));
    }
}
