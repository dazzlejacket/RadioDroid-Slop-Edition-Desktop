/*
 * Ported from RadioDroid (radiodroid-modern) recording/AudioContainerSniffer.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;

/**
 * Reads the container of a stream out of the first bytes of the stream.
 *
 * <p>The name of a recording must carry the container that the bytes really
 * have. The bytes of a stream are the only truth about it, so they are read:
 * a frame of MPEG audio, a frame of AAC, the magic number of an Ogg stream
 * and so on. A guess would write the AAC of a station into a file that is
 * called ".mp3", and no player would read that file.</p>
 *
 * <p>The class has no Android dependency, so the rules can be checked in a
 * unit test.</p>
 */
public final class AudioContainerSniffer {

    /**
     * How many bytes are needed to tell the containers apart.
     *
     * <p>The transport stream needs 189 bytes, because its second sync byte
     * comes after 188 bytes. The others need fewer.</p>
     */
    public static final int SNIFF_LENGTH = 512;

    private AudioContainerSniffer() {
    }

    /**
     * Reads the container out of the bytes of a stream.
     *
     * @param data   the bytes.
     * @param offset the first byte to look at.
     * @param length how many bytes may be looked at.
     * @return the container, or {@link AudioContainer#UNKNOWN} when the bytes
     *         do not belong to a container that is known here.
     */
    @NotNull
    public static AudioContainer sniff(@Nullable byte[] data, int offset, int length) {
        if (data == null || length <= 0 || offset < 0 || offset >= data.length) {
            return AudioContainer.UNKNOWN;
        }

        final int available = Math.min(length, data.length - offset);
        if (available <= 0) {
            return AudioContainer.UNKNOWN;
        }

        // A tag of the id3 kind stands in front of the audio of a stream. The
        // tag says nothing about the audio behind it, so the search continues
        // behind the tag. A tag alone is the tag of an mp3 stream, which is
        // what almost every stream with a tag carries.
        if (startsWith(data, offset, available, "ID3")) {
            final int behindTag = offsetBehindId3Tag(data, offset, available);
            if (behindTag < 0) {
                return AudioContainer.MP3;
            }
            if (behindTag >= data.length) {
                return AudioContainer.MP3;
            }
            return sniff(data, behindTag, data.length - behindTag);
        }

        if (startsWith(data, offset, available, "OggS")) {
            return AudioContainer.OGG;
        }

        if (startsWith(data, offset, available, "fLaC")) {
            return AudioContainer.FLAC;
        }

        if (startsWith(data, offset, available, "RIFF")
                && available >= 12
                && startsWith(data, offset + 8, available - 8, "WAVE")) {
            return AudioContainer.WAV;
        }

        // A transport stream starts with the byte 0x47 and repeats it every
        // 188 bytes. The second sync byte is what tells the transport stream
        // apart from a stream that happens to start with 0x47.
        if (available >= 189
                && (data[offset] & 0xFF) == 0x47
                && (data[offset + 188] & 0xFF) == 0x47) {
            return AudioContainer.MPEG_TS;
        }

        // An ISO base media file starts with a box. The name of the box is
        // at the fourth byte.
        if (available >= 8) {
            final String box = new String(data, offset + 4, 4, StandardCharsets.US_ASCII);
            if (box.equals("ftyp") || box.equals("styp") || box.equals("moof")
                    || box.equals("sidx") || box.equals("moov") || box.equals("mdat")) {
                return AudioContainer.MP4;
            }
        }

        // The audio of MPEG and the audio of AAC both begin with eleven
        // sync bits. The layer bits tell them apart: layer 00 is not allowed
        // for the audio of MPEG, so it can only be AAC.
        if (available >= 2
                && (data[offset] & 0xFF) == 0xFF
                && ((data[offset + 1] & 0xE0) == 0xE0)) {
            final int layer = (data[offset + 1] >> 1) & 0x03;
            return (layer == 0) ? AudioContainer.AAC : AudioContainer.MP3;
        }

        return AudioContainer.UNKNOWN;
    }

    /**
     * Reads the container out of the bytes of a stream.
     *
     * <p>The place where the audio of the stream begins is looked for, and
     * the container is read behind it. A recording or a part of a stream can
     * begin in the middle of a frame, and the bytes of such a piece do not
     * tell the container at their first place.</p>
     *
     * @param data   the bytes.
     * @param offset the first byte to look at.
     * @param length how many bytes may be looked at.
     * @return the container, or {@link AudioContainer#UNKNOWN} when the bytes
     *         do not belong to a container that is known here.
     */
    @NotNull
    public static AudioContainer sniffFirstFrame(@Nullable byte[] data, int offset, int length) {
        // A transport stream carries the audio of the station inside its
        // packets. The first frame of the audio is therefore found inside the
        // stream, and the stream would be taken for plain audio and written
        // into a file that is called ".mp3". The pattern of the packets is
        // looked at before the audio is looked for.
        final AudioContainer head = sniff(data, offset, length);
        if (head == AudioContainer.MPEG_TS) {
            return head;
        }

        final int frame = findAudioStart(data, offset, length);

        if (frame >= 0) {
            final AudioContainer container = sniff(data, frame, data.length - frame);
            if (container.isKnown()) {
                return container;
            }
        }

        return sniff(data, offset, length);
    }

    /**
     * The place where the audio of the stream begins.
     *
     * <p>A tag of the id3 kind stands in front of the audio. The search for
     * the first frame begins behind the tag, so that a byte that only looks
     * like a frame inside the tag is not taken for the beginning of the
     * audio.</p>
     *
     * @param data   the bytes.
     * @param offset the first byte to look at.
     * @param length how many bytes may be looked at.
     * @return the place of the first byte of the audio, or -1 when no frame
     *         was found.
     */
    public static int findAudioStart(@Nullable byte[] data, int offset, int length) {
        if (data == null || length <= 0) {
            return -1;
        }

        final int available = Math.min(length, data.length - offset);
        if (available <= 0) {
            return -1;
        }

        int from = offset;
        if (startsWith(data, offset, available, "ID3")) {
            final int behindTag = offsetBehindId3Tag(data, offset, available);
            if (behindTag > offset && behindTag < offset + available) {
                from = behindTag;
            }
        }

        return MpegFrameAligner.findFrameStart(data, from, offset + available - from);
    }

    /**
     * Reads the container out of the bytes of a stream.
     *
     * @param data the bytes.
     * @return the container, or {@link AudioContainer#UNKNOWN}.
     */
    @NotNull
    public static AudioContainer sniff(@Nullable byte[] data) {
        if (data == null) {
            return AudioContainer.UNKNOWN;
        }
        return sniff(data, 0, data.length);
    }

    /**
     * The place behind a tag of the id3 kind, where the audio starts.
     *
     * @param data      the bytes.
     * @param offset    the place of the tag.
     * @param available how many bytes may be looked at.
     * @return the place behind the tag, or -1 when the size of the tag could
     *         not be read.
     */
    public static int offsetBehindId3Tag(@NotNull byte[] data, int offset, int available) {
        // The tag has a header of ten bytes. The size of the tag stands in
        // the last four bytes of the header, with seven bits per byte, so
        // that the size can be bigger than 127 without a sign.
        if (available < 10) {
            return -1;
        }

        final int size = ((data[offset + 6] & 0x7F) << 21)
                | ((data[offset + 7] & 0x7F) << 14)
                | ((data[offset + 8] & 0x7F) << 7)
                | (data[offset + 9] & 0x7F);

        final int footer = (data[offset + 5] & 0x10) != 0 ? 10 : 0;

        return offset + 10 + size + footer;
    }

    private static boolean startsWith(@NotNull byte[] data, int offset, int available,
                                      @NotNull String text) {
        final int length = text.length();
        if (available < length) {
            return false;
        }
        for (int i = 0; i < length; i++) {
            if (data[offset + i] != (byte) text.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
