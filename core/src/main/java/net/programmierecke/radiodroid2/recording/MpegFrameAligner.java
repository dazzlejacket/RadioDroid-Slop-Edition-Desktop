/*
 * Ported from RadioDroid (radiodroid-modern) recording/MpegFrameAligner.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Finds the beginning of a frame of audio in a stream of bytes.
 *
 * <p>A clip that is taken out of a stream in the middle does not begin at the
 * beginning of a frame. The first bytes of such a clip are the rest of a
 * frame, and a player that reads them complains or skips them. The first
 * frame that begins inside the clip is therefore looked for, so that the
 * clip begins where the audio really begins.</p>
 *
 * <p>The class has no Android dependency, so the rules can be checked in a
 * unit test.</p>
 */
public final class MpegFrameAligner {

    /** How far the search looks for a frame. */
    public static final int SEARCH_LIMIT = 8192;

    private MpegFrameAligner() {
    }

    /**
     * Looks for the beginning of a frame of audio.
     *
     * @param data   the bytes.
     * @param offset the first byte that may be looked at.
     * @param length how many bytes may be looked at.
     * @return the place of the first byte of the frame, or -1 when no frame
     *         was found.
     */
    public static int findFrameStart(@Nullable byte[] data, int offset, int length) {
        if (data == null || length <= 0) {
            return -1;
        }

        final int end = Math.min(data.length, offset + length);
        final int limit = Math.min(end, offset + SEARCH_LIMIT);

        for (int i = offset; i + 1 < limit; i++) {
            if ((data[i] & 0xFF) != 0xFF) {
                continue;
            }
            // The header of the audio of MPEG has four bytes, the header of
            // AAC has seven. A frame is only taken for one when all of its
            // header lies inside the bytes that were given.
            if (i + 3 < limit && isMpegAudioFrame(data, i)) {
                return i;
            }
            if (i + 7 <= limit && isAdtsFrame(data, i, limit)) {
                return i;
            }
        }

        return -1;
    }

    /**
     * Whether the bytes at the place are the header of a frame of the audio
     * of MPEG.
     *
     * <p>The header has eleven sync bits, then the version, then the layer,
     * then the rate of the bits and the rate of the samples. A version of 01
     * and a layer of 00 are not allowed, and a rate of 1111 means that the
     * header is broken. Those rules keep a byte that only looks like a sync
     * from being taken for a frame.</p>
     */
    public static boolean isMpegAudioFrame(@NotNull byte[] data, int offset) {
        if (offset < 0 || offset + 3 >= data.length) {
            return false;
        }

        final int first = data[offset] & 0xFF;
        final int second = data[offset + 1] & 0xFF;
        final int third = data[offset + 2] & 0xFF;

        if (first != 0xFF || (second & 0xE0) != 0xE0) {
            return false;
        }

        final int version = (second >> 3) & 0x03;
        if (version == 0x01) {
            // 01 is not allowed.
            return false;
        }

        final int layer = (second >> 1) & 0x03;
        if (layer == 0x00) {
            // 00 is not allowed for the audio of MPEG.
            return false;
        }

        final int bitrateIndex = (third >> 4) & 0x0F;
        if (bitrateIndex == 0x00 || bitrateIndex == 0x0F) {
            // 0000 means "free" and 1111 means that the header is broken.
            return false;
        }

        final int sampleRateIndex = (third >> 2) & 0x03;
        if (sampleRateIndex == 0x03) {
            // 11 is not allowed.
            return false;
        }

        return true;
    }

    /**
     * Whether the bytes at the place are the header of a frame of AAC.
     *
     * <p>The header of ADTS has twelve sync bits, then the layer, which must
     * be 00 for AAC, then the rate of the samples, which must not be the
     * reserved one. The length of the frame must at least cover the
     * header.</p>
     */
    public static boolean isAdtsFrame(@NotNull byte[] data, int offset, int end) {
        if (offset < 0 || offset + 6 >= data.length || offset + 7 > end) {
            return false;
        }

        final int first = data[offset] & 0xFF;
        final int second = data[offset + 1] & 0xFF;
        final int third = data[offset + 2] & 0xFF;
        final int fourth = data[offset + 3] & 0xFF;
        final int fifth = data[offset + 4] & 0xFF;
        final int sixth = data[offset + 5] & 0xFF;

        if (first != 0xFF || (second & 0xF0) != 0xF0) {
            return false;
        }

        if (((second >> 1) & 0x03) != 0x00) {
            // The layer of AAC is 00.
            return false;
        }

        if (((third >> 2) & 0x0F) == 0x0F) {
            // The rate of the samples 1111 is reserved.
            return false;
        }

        final int frameLength = ((fourth & 0x03) << 11)
                | ((fifth & 0xFF) << 3)
                | ((sixth & 0xE0) >> 5);

        return frameLength >= 7;
    }
}
