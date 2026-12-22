/*
 * Ported from RadioDroid (radiodroid-modern) recording/AudioContainer.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording;

/**
 * The container of the audio bytes that a radio stream delivers.
 *
 * <p>The bytes of a live stream are written into the recording file as they
 * are. The name of the file must therefore carry the container that the bytes
 * really have, and not the container that the stream is assumed to have. A
 * stream of AAC that is written into a file called ".mp3" produces a file that
 * no player reads.</p>
 *
 * <p>The class has no Android dependency, so the rules can be checked in a
 * unit test.</p>
 */
public enum AudioContainer {

    /** MPEG audio, layer 3. The stream carries the frames of the songs. */
    MP3("mp3", "audio/mpeg"),

    /** AAC in an ADTS stream. The frames carry a seven byte header. */
    AAC("aac", "audio/aac"),

    /** Ogg, with Vorbis or Opus inside. */
    OGG("ogg", "audio/ogg"),

    /** FLAC. */
    FLAC("flac", "audio/flac"),

    /**
     * A transport stream, as the segments of an HLS stream carry it.
     *
     * <p>The type of the file is "video/mp2ts", the type that MediaStore
     * gives a transport stream itself. With that type the name of the file
     * stays as it is, and with the type "video/mp2t" MediaStore would add an
     * extension of its own to a name that already has one.</p>
     */
    MPEG_TS("ts", "video/mp2ts"),

    /** An ISO base media file, with the audio of an HLS stream in it. */
    MP4("m4a", "audio/mp4"),

    /** A wave file. */
    WAV("wav", "audio/wav"),

    /** The bytes could not be read as a known container. */
    UNKNOWN("", "application/octet-stream");

    private final String extension;
    private final String mimeType;

    AudioContainer(String extension, String mimeType) {
        this.extension = extension;
        this.mimeType = mimeType;
    }

    /** The extension of the file, without the dot. Empty when unknown. */
    public String getExtension() {
        return extension;
    }

    /** The type of the file, as MediaStore wants it. */
    public String getMimeType() {
        return mimeType;
    }

    /** Whether the container is known and can be written into a file. */
    public boolean isKnown() {
        return this != UNKNOWN;
    }

    /**
     * The container that belongs to an extension of a file.
     *
     * @param extension the extension of the file, without the dot.
     * @return the container, or {@link #UNKNOWN} when the extension is not
     *         known.
     */
    public static AudioContainer fromExtension(String extension) {
        if (extension == null) {
            return UNKNOWN;
        }

        switch (extension.trim().toLowerCase(java.util.Locale.US)) {
            case "mp3":
            case "mpga":
                return MP3;
            case "aac":
                return AAC;
            case "ogg":
            case "oga":
            case "opus":
                return OGG;
            case "flac":
                return FLAC;
            case "ts":
            case "m2ts":
            case "mpegts":
                return MPEG_TS;
            case "m4a":
            case "mp4":
            case "m4b":
                return MP4;
            case "wav":
                return WAV;
            default:
                return UNKNOWN;
        }
    }

    /**
     * The container that belongs to a type of the stream.
     *
     * <p>The type of the stream is the one that the player reports, and it is
     * only a hint: the bytes themselves are the truth. The hint is used when
     * the bytes could not be read.</p>
     *
     * @param mimeType the type of the stream, for example "audio/mpeg".
     * @return the container, or {@link #UNKNOWN} when the type is not known.
     */
    public static AudioContainer fromMimeType(String mimeType) {
        if (mimeType == null) {
            return UNKNOWN;
        }

        final String type = mimeType.trim().toLowerCase(java.util.Locale.US);

        if (type.startsWith("audio/mpeg") || type.equals("audio/mpeg3")) {
            return MP3;
        }
        if (type.startsWith("audio/mp4a-latm") || type.equals("audio/aac")) {
            return AAC;
        }
        if (type.startsWith("audio/ogg") || type.startsWith("audio/opus")) {
            return OGG;
        }
        if (type.startsWith("audio/flac")) {
            return FLAC;
        }
        if (type.startsWith("video/mp2t") || type.startsWith("application/mp2t")) {
            return MPEG_TS;
        }
        if (type.startsWith("audio/mp4")) {
            return MP4;
        }
        if (type.startsWith("audio/wav") || type.startsWith("audio/x-wav")) {
            return WAV;
        }

        return UNKNOWN;
    }
}
