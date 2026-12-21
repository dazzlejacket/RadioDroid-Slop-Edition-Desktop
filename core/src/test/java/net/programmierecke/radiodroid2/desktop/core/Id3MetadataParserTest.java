package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import net.programmierecke.radiodroid2.station.live.metadata.Id3MetadataParser;

import org.junit.jupiter.api.Test;

class Id3MetadataParserTest {

    @Test
    void readsId3v23TextFrames() {
        byte[] tag = buildTag(new String[][]{
                {"TIT2", "Midnight City"},
                {"TPE1", "M83"},
                {"TALB", "Hurry Up, We're Dreaming"}
        });
        Map<String, String> parsed = Id3MetadataParser.parse(tag);
        assertEquals("Midnight City", parsed.get("title"));
        assertEquals("M83", parsed.get("artist"));
        assertEquals("Hurry Up, We're Dreaming", parsed.get("album"));
        assertTrue(Id3MetadataParser.isId3Header(tag));
    }

    @Test
    void rejectsNonId3Bytes() {
        Map<String, String> parsed = Id3MetadataParser.parse("not a tag".getBytes(StandardCharsets.UTF_8));
        assertTrue(parsed.isEmpty());
    }

    private static byte[] buildTag(String[][] frames) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (String[] frame : frames) {
            byte[] payload = new byte[1 + frame[1].length()];
            payload[0] = 3; // UTF-8
            System.arraycopy(frame[1].getBytes(StandardCharsets.UTF_8), 0, payload, 1, frame[1].length());
            body.write(frame[0].getBytes(StandardCharsets.ISO_8859_1), 0, 4);
            int size = payload.length;
            body.write((size >>> 24) & 0xff);
            body.write((size >>> 16) & 0xff);
            body.write((size >>> 8) & 0xff);
            body.write(size & 0xff);
            body.write(0);
            body.write(0);
            body.write(payload, 0, payload.length);
        }
        byte[] frameBytes = body.toByteArray();
        int tagSize = frameBytes.length;
        ByteArrayOutputStream tag = new ByteArrayOutputStream();
        tag.write('I');
        tag.write('D');
        tag.write('3');
        tag.write(3); // v2.3
        tag.write(0);
        tag.write(0);
        tag.write((tagSize >>> 21) & 0x7f);
        tag.write((tagSize >>> 14) & 0x7f);
        tag.write((tagSize >>> 7) & 0x7f);
        tag.write(tagSize & 0x7f);
        tag.write(frameBytes, 0, frameBytes.length);
        return tag.toByteArray();
    }
}
