/*
 * Ported from RadioDroid (radiodroid-modern) recording/AudioFrameTiming.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The time of the places of an audio file.
 *
 * <p>The time of a recording is not the time of the clock. The file holds the
 * frames of the audio, and every frame lasts a known time. This class reads
 * the frames while they are written and knows, for every place in the file,
 * the moment at which the sound of that place is heard.</p>
 *
 * <p>This is what the list of the songs of a recording needs. The station
 * says the name of a song in a block of metadata that sits in the stream at a
 * known place, and the time of that place in the file is the time of the
 * song. The clock would be wrong: a stream that breaks and is opened again
 * loses seconds that the clock counts and the file does not have.</p>
 *
 * <p>The class has no Android dependency, so that the rules can be checked in
 * a unit test.</p>
 */
public final class AudioFrameTiming {

    /** The kind of the frames that the class reads. */
    public enum Kind {
        /** Nothing was read yet, or the frames are of a kind that is not known. */
        NONE,
        /** The frames are of the audio of MPEG: an MP3 file. */
        MPEG,
        /** The frames are of AAC: an ADTS stream. */
        ADTS
    }

    /**
     * One frame of the audio, and the time at which it begins.
     */
    private static final class Frame {
        final long byteOffset;
        final long millis;
        final int length;
        final long durationMillis;

        Frame(long byteOffset, long millis, int length, long durationMillis) {
            this.byteOffset = byteOffset;
            this.millis = millis;
            this.length = length;
            this.durationMillis = durationMillis;
        }
    }

    private static final int[] BITRATES_MPEG1_LAYER1 =
            {0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448, 0};
    private static final int[] BITRATES_MPEG1_LAYER2 =
            {0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384, 0};
    private static final int[] BITRATES_MPEG1_LAYER3 =
            {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0};
    private static final int[] BITRATES_MPEG2_LAYER1 =
            {0, 32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176, 192, 224, 256, 0};
    private static final int[] BITRATES_MPEG2_LAYER2 =
            {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0};
    private static final int[] BITRATES_MPEG2_LAYER3 =
            {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0};

    private static final int[] SAMPLE_RATES_MPEG1 = {44100, 48000, 32000};
    private static final int[] SAMPLE_RATES_MPEG2 = {22050, 24000, 16000};
    private static final int[] SAMPLE_RATES_MPEG25 = {11025, 12000, 8000};

    private static final int[] SAMPLE_RATES_ADTS =
            {96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350};

    /** The frames that were read, and the time at which they begin. */
    private final List<Frame> frames = new ArrayList<>();

    /** The kind of the frames that were read. */
    private Kind kind = Kind.NONE;

    /** The number of bytes that were given to the class. */
    private long bytesSeen = 0L;

    /** The time of the audio that was read. */
    private long totalMillis = 0L;

    /**
     * Gives the bytes of the audio to the class.
     *
     * <p>The bytes are the bytes of the file of the recording, in the order in
     * which they are written. The class looks for the frames in them and
     * keeps the time of every frame.</p>
     *
     * @param data   the bytes.
     * @param offset the first byte that is given.
     * @param length how many bytes are given.
     */
    public void add(@NotNull byte[] data, int offset, int length) {
        if (data == null || length <= 0) {
            return;
        }
        final int end = Math.min(data.length, offset + length);
        int position = Math.max(0, offset);

        while (position + 4 <= end) {
            final int frameLength = frameLengthAt(data, position, end);
            if (frameLength <= 0) {
                // The bytes here are not the beginning of a frame. One byte is
                // left out, and the search goes on: a stream that was cut in
                // the middle of a frame has to find its way back.
                position++;
                continue;
            }
            final long duration = durationOfFrameAt(data, position);
            frames.add(new Frame(bytesSeen + (position - offset), totalMillis,
                    frameLength, duration));
            totalMillis += duration;
            position += frameLength;
        }

        bytesSeen += (end - Math.max(0, offset));
    }

    /**
     * Whether the class knows the time of the places of the file.
     *
     * @return true when the frames of the file were understood.
     */
    public boolean knowsTheTime() {
        return kind != Kind.NONE && !frames.isEmpty();
    }

    /**
     * The kind of the frames that were read.
     */
    @NotNull
    public Kind getKind() {
        return kind;
    }

    /**
     * The time of the whole file.
     *
     * @return the length of the audio in milliseconds, or 0 when the frames
     *         were not understood.
     */
    public long getTotalMillis() {
        return totalMillis;
    }

    /**
     * The number of bytes that were given to the class.
     */
    public long getBytesSeen() {
        return bytesSeen;
    }

    /**
     * The moment at which the sound of a place of the file is heard.
     *
     * @param byteOffset the place in the file.
     * @return the moment from the beginning of the file, in milliseconds.
     */
    public long millisAt(long byteOffset) {
        if (frames.isEmpty() || byteOffset <= 0L) {
            return 0L;
        }
        Frame found = null;
        // The frames come in the order of the file, so the last frame that
        // begins before the place is the one that carries the time.
        for (int i = frames.size() - 1; i >= 0; i--) {
            final Frame frame = frames.get(i);
            if (frame.byteOffset <= byteOffset) {
                found = frame;
                break;
            }
        }
        if (found == null) {
            return 0L;
        }
        final long insideTheFrame = byteOffset - found.byteOffset;
        if (insideTheFrame >= found.length) {
            // The place is behind the last frame that was read.
            return found.millis + found.durationMillis;
        }
        // The place is inside the frame. The sound of a frame is spread over
        // its time, so the time of the place is found by the share of the
        // frame that lies before it.
        final long share = (found.durationMillis * insideTheFrame) / found.length;
        return found.millis + share;
    }

    /**
     * The place where the first frame begins whose time has reached a moment.
     *
     * <p>Used by the desktop time shift to start a copied span on a frame
     * boundary, so a player never begins in the middle of a frame.</p>
     *
     * @param millis the moment from the beginning of the file.
     * @return the byte offset of that frame, or the end of what was read when
     *         no frame reached the moment.
     */
    public long byteOffsetAtOrAfter(long millis) {
        if (millis <= 0L) {
            return 0L;
        }
        for (int i = 0; i < frames.size(); i++) {
            final Frame frame = frames.get(i);
            if (frame.millis >= millis) {
                return frame.byteOffset;
            }
        }
        return bytesSeen;
    }

    /**
     * The length of the frame that begins at the place.
     *
     * @return the number of bytes of the frame, or -1 when the bytes there
     *         are not the beginning of a frame.
     */
    private int frameLengthAt(@NotNull byte[] data, int position, int end) {
        if (kind == Kind.ADTS) {
            return adtsFrameLength(data, position, end);
        }
        if (kind == Kind.MPEG) {
            return mpegFrameLength(data, position, end);
        }
        // The kind of the file is not known yet. MPEG is looked for first,
        // because the header of MPEG and the header of AAC are hard to tell
        // apart, and a stream of MPEG is the common case.
        final int mpeg = mpegFrameLength(data, position, end);
        if (mpeg > 0) {
            kind = Kind.MPEG;
            return mpeg;
        }
        final int adts = adtsFrameLength(data, position, end);
        if (adts > 0) {
            kind = Kind.ADTS;
            return adts;
        }
        return -1;
    }

    /**
     * The time of the frame that begins at the place.
     */
    private long durationOfFrameAt(@NotNull byte[] data, int position) {
        if (kind == Kind.ADTS) {
            final int sampleRate = adtsSampleRate(data, position);
            if (sampleRate <= 0) {
                return 0L;
            }
            return (1024L * 1000L) / sampleRate;
        }
        final int second = data[position + 1] & 0xFF;
        final int third = data[position + 2] & 0xFF;
        final int version = (second >> 3) & 0x03;
        final int layer = (second >> 1) & 0x03;
        final int sampleRate = sampleRateOf(version, (third >> 2) & 0x03);
        final int samples = samplesPerFrame(version, layer);
        if (sampleRate <= 0 || samples <= 0) {
            return 0L;
        }
        return (samples * 1000L) / sampleRate;
    }

    /**
     * The length of a frame of the audio of MPEG.
     */
    private static int mpegFrameLength(@NotNull byte[] data, int position, int end) {
        if (position + 4 > end) {
            return -1;
        }
        if (!MpegFrameAligner.isMpegAudioFrame(data, position)) {
            return -1;
        }
        final int second = data[position + 1] & 0xFF;
        final int third = data[position + 2] & 0xFF;
        final int fourth = data[position + 3] & 0xFF;
        final int version = (second >> 3) & 0x03;
        final int layer = (second >> 1) & 0x03;
        final int bitrateIndex = (third >> 4) & 0x0F;
        final int sampleRateIndex = (third >> 2) & 0x03;
        final int padding = (fourth >> 1) & 0x01;

        final int bitrate = bitrateOf(version, layer, bitrateIndex);
        final int sampleRate = sampleRateOf(version, sampleRateIndex);
        if (bitrate <= 0 || sampleRate <= 0) {
            return -1;
        }

        if (layer == 3) {
            // The layer I has the length in four steps.
            return ((12 * bitrate * 1000) / sampleRate + padding) * 4;
        }
        final int coefficient = (version == 3) ? 144 : 72;
        return (coefficient * bitrate * 1000) / sampleRate + padding;
    }

    /**
     * The length of a frame of AAC.
     */
    private static int adtsFrameLength(@NotNull byte[] data, int position, int end) {
        if (position + 7 > end) {
            return -1;
        }
        if (!MpegFrameAligner.isAdtsFrame(data, position, end)) {
            return -1;
        }
        final int fourth = data[position + 3] & 0xFF;
        final int fifth = data[position + 4] & 0xFF;
        final int sixth = data[position + 5] & 0xFF;
        return ((fourth & 0x03) << 11) | ((fifth & 0xFF) << 3) | ((sixth & 0xE0) >> 5);
    }

    /**
     * The rate of the samples of a frame of AAC.
     */
    private static int adtsSampleRate(@NotNull byte[] data, int position) {
        if (position + 3 >= data.length) {
            return 0;
        }
        final int index = ((data[position + 2] >> 2) & 0x0F);
        if (index < 0 || index >= SAMPLE_RATES_ADTS.length) {
            return 0;
        }
        return SAMPLE_RATES_ADTS[index];
    }

    /**
     * The rate of the bits of a frame of the audio of MPEG.
     */
    private static int bitrateOf(int version, int layer, int bitrateIndex) {
        if (bitrateIndex <= 0 || bitrateIndex >= 15) {
            return 0;
        }
        final boolean mpeg1 = (version == 3);
        if (layer == 3) {
            return (mpeg1 ? BITRATES_MPEG1_LAYER1 : BITRATES_MPEG2_LAYER1)[bitrateIndex];
        }
        if (layer == 2) {
            return (mpeg1 ? BITRATES_MPEG1_LAYER2 : BITRATES_MPEG2_LAYER2)[bitrateIndex];
        }
        return (mpeg1 ? BITRATES_MPEG1_LAYER3 : BITRATES_MPEG2_LAYER3)[bitrateIndex];
    }

    /**
     * The rate of the samples of a frame of the audio of MPEG.
     */
    private static int sampleRateOf(int version, int sampleRateIndex) {
        if (sampleRateIndex < 0 || sampleRateIndex > 2) {
            return 0;
        }
        if (version == 3) {
            return SAMPLE_RATES_MPEG1[sampleRateIndex];
        }
        if (version == 2) {
            return SAMPLE_RATES_MPEG2[sampleRateIndex];
        }
        return SAMPLE_RATES_MPEG25[sampleRateIndex];
    }

    /**
     * The number of the samples of a frame of the audio of MPEG.
     */
    private static int samplesPerFrame(int version, int layer) {
        if (layer == 3) {
            return 384;
        }
        if (version == 3) {
            return 1152;
        }
        return (layer == 2) ? 1152 : 576;
    }

    /**
     * The moment at which the sound of a place of the file is heard, when the
     * place is known only by the clock.
     *
     * @param byteOffset the place in the file.
     * @param millis     the moment that the clock says.
     * @return the moment of the audio, or the moment of the clock when the
     *         frames of the file are not known.
     */
    public long millisAt(long byteOffset, long millis) {
        return knowsTheTime() ? millisAt(byteOffset) : millis;
    }

    /**
     * The name of the kind of the frames, for the log.
     */
    @NotNull
    @Override
    public String toString() {
        return kind + " with " + frames.size() + " frames and "
                + totalMillis + " milliseconds";
    }

    /**
     * The time of the frames of a file that is not read by this class.
     *
     * @return a class that does not know the time.
     */
    @NotNull
    public static AudioFrameTiming unknown() {
        return new AudioFrameTiming();
    }

    /**
     * The kind of the frames of a container.
     *
     * @param container the container of the file.
     * @return the kind of the frames that the container holds.
     */
    @NotNull
    public static Kind kindOf(@Nullable AudioContainer container) {
        if (container == null) {
            return Kind.NONE;
        }
        if (container == AudioContainer.MP3) {
            return Kind.MPEG;
        }
        if (container == AudioContainer.AAC) {
            return Kind.ADTS;
        }
        return Kind.NONE;
    }
}
