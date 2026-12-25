/*
 * Ported from RadioDroid (radiodroid-modern) station/StreamQuality.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 */
package net.programmierecke.radiodroid2.station;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Pure Java model and formatter for stream audio quality.
 *
 * <p>Strictly distinguishes verified playback measurements (from Media3 / libVLC)
 * from directory-reported values (from Radio Browser). Never invents bitrate,
 * sample rate, or channel values when unknown.</p>
 */
public final class StreamQuality {

    public enum PreferredQuality {
        AUTO("auto", Integer.MAX_VALUE),
        HIGHEST("highest", Integer.MAX_VALUE),
        BALANCED("balanced", 192_000),
        DATA_SAVER("data_saver", 96_000);

        public final String key;
        public final int maxAudioBitrateBps;

        PreferredQuality(String key, int maxAudioBitrateBps) {
            this.key = key;
            this.maxAudioBitrateBps = maxAudioBitrateBps;
        }

        public static PreferredQuality fromKey(String key) {
            if (key != null) {
                for (PreferredQuality q : values()) {
                    if (q.key.equalsIgnoreCase(key.trim())) {
                        return q;
                    }
                }
            }
            return AUTO;
        }

        public int score(StreamQuality q) {
            if (q == null) return 0;
            int br = q.bitrateKbps;
            int codecBonus = 0;
            if ("FLAC".equals(q.codec)) codecBonus = 25;
            else if ("AAC+".equals(q.codec) || "OPUS".equals(q.codec)) codecBonus = 20;
            else if ("AAC".equals(q.codec)) codecBonus = 15;
            else if ("OGG".equals(q.codec)) codecBonus = 12;
            else if ("MP3".equals(q.codec)) codecBonus = 8;
            int verifiedBonus = q.verified ? 30 : 0;

            switch (this) {
                case HIGHEST:
                    return verifiedBonus + codecBonus + br * 2;
                case DATA_SAVER:
                    if (br <= 0) return verifiedBonus + codecBonus;
                    if (br <= 96) return verifiedBonus + codecBonus + 200 - Math.abs(64 - br);
                    return verifiedBonus + codecBonus + Math.max(0, 120 - (br - 96));
                case BALANCED:
                    if (br <= 0) return verifiedBonus + codecBonus;
                    if (br <= 192) return verifiedBonus + codecBonus + 200 - Math.abs(128 - br);
                    return verifiedBonus + codecBonus + Math.max(0, 180 - (br - 192) / 2);
                case AUTO:
                default:
                    return verifiedBonus + codecBonus + Math.min(br, 320);
            }
        }
    }

    private static final Pattern GROUP_SUFFIX = Pattern.compile(
            "(?i)(?:\\s*[\\[(]\\s*(?:\\d{2,4}\\s*k(?:bps)?|aac\\+?|mp3|ogg|opus|flac|hls|hq|lq|hd|sd|low|high|mobile|stream\\s*\\d*)\\s*[\\])]"
                    + "|\\s*[-–—]\\s*(?:\\d{2,4}\\s*k(?:bps)?|aac\\+?|mp3|ogg|opus|flac|hls|hq|lq|hd|high|low)\\s*$)+");

    private static final Map<String, StreamQuality> VERIFIED_CACHE =
            Collections.synchronizedMap(new LinkedHashMap<String, StreamQuality>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, StreamQuality> eldest) {
                    return size() > 512;
                }
            });

    public final String codec;
    public final int bitrateKbps;
    public final int sampleRateHz;
    public final int channelCount;
    public final boolean verified;
    public final boolean hlsAdaptive;

    public StreamQuality(String codec, int bitrateKbps, int sampleRateHz, int channelCount,
                         boolean verified, boolean hlsAdaptive) {
        this.codec = normalizeCodec(codec, null);
        this.bitrateKbps = Math.max(0, bitrateKbps);
        this.sampleRateHz = Math.max(0, sampleRateHz);
        this.channelCount = Math.max(0, channelCount);
        this.verified = verified;
        this.hlsAdaptive = hlsAdaptive;
    }

    public static StreamQuality reported(String codec, int bitrateKbps, boolean hls) {
        return new StreamQuality(codec, bitrateKbps, 0, 0, false, hls);
    }

    public static StreamQuality verified(String mimeOrCodec, String codecsParam,
                                         int bitrateBps, int sampleRateHz,
                                         int channelCount, boolean hlsAdaptive) {
        String normCodec = normalizeCodec(mimeOrCodec, codecsParam);
        int kbps = bitrateBps > 0 ? Math.round(bitrateBps / 1000f) : 0;
        return new StreamQuality(normCodec, kbps, sampleRateHz, channelCount, true, hlsAdaptive);
    }

    public static void rememberVerified(String stationKey, StreamQuality quality) {
        if (stationKey == null || stationKey.trim().isEmpty() || quality == null || !quality.verified) return;
        VERIFIED_CACHE.put(stationKey.trim(), quality);
    }

    public static StreamQuality getVerified(String stationKey) {
        if (stationKey == null || stationKey.trim().isEmpty()) return null;
        return VERIFIED_CACHE.get(stationKey.trim());
    }

    public boolean isEmpty() {
        return codec.isEmpty() && bitrateKbps <= 0 && sampleRateHz <= 0 && channelCount <= 0 && !hlsAdaptive;
    }

    public String conciseLabel() {
        StringBuilder sb = new StringBuilder();
        if (!codec.isEmpty()) {
            sb.append(codec);
        } else if (hlsAdaptive) {
            sb.append("HLS");
        }
        if (bitrateKbps > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(bitrateKbps).append(" kbps");
        }
        return sb.toString();
    }

    public String detailedLabel() {
        StringBuilder sb = new StringBuilder();
        String concise = conciseLabel();
        if (!concise.isEmpty()) {
            sb.append(concise);
        }
        String rate = formatSampleRate(sampleRateHz);
        if (!rate.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(rate);
        }
        String ch = formatChannels(channelCount);
        if (!ch.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(ch);
        }
        return sb.toString();
    }

    public String nowPlayingLabel() {
        return conciseLabel();
    }

    /** Sample rate and channels for the station details, without repeating codec and bitrate. */
    public String technicalDetailsLabel() {
        StringBuilder sb = new StringBuilder();
        String rate = formatSampleRate(sampleRateHz);
        if (!rate.isEmpty()) {
            sb.append(rate);
        }
        String channels = formatChannels(channelCount);
        if (!channels.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(channels);
        }
        return sb.toString();
    }

    public static String formatSampleRate(int sampleRateHz) {
        if (sampleRateHz <= 0) return "";
        if (sampleRateHz % 1000 == 0) {
            return (sampleRateHz / 1000) + " kHz";
        }
        return String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000.0);
    }

    public static String formatChannels(int channelCount) {
        if (channelCount <= 0) return "";
        if (channelCount == 1) return "Mono";
        if (channelCount == 2) return "Stereo";
        return channelCount + "ch";
    }

    public static String normalizeCodec(String raw, String codecsParam) {
        String combined = ((raw == null ? "" : raw) + " " + (codecsParam == null ? "" : codecsParam))
                .trim().toLowerCase(Locale.ROOT);
        if (combined.isEmpty() || "unknown".equals(combined)) return "";
        if (combined.contains("mp4a.40.5") || combined.contains("mp4a.40.29")
                || combined.contains("aac+") || combined.contains("he-aac") || combined.contains("aacp")) {
            return "AAC+";
        }
        if (combined.contains("aac") || combined.contains("mp4a") || combined.contains("m4a")) {
            return "AAC";
        }
        if (combined.contains("opus")) {
            return "OPUS";
        }
        if (combined.contains("flac")) {
            return "FLAC";
        }
        if (combined.contains("vorb") || combined.contains("ogg")) {
            return "OGG";
        }
        if (combined.contains("mp3") || combined.contains("mpeg") || combined.contains("mpga")) {
            return "MP3";
        }
        if (combined.contains("wma")) {
            return "WMA";
        }
        if (combined.contains("pcm") || combined.contains("wav")) {
            return "PCM";
        }
        String clean = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (clean.startsWith("AUDIO/")) {
            clean = clean.substring(6);
        }
        return clean.length() > 12 ? clean.substring(0, 12) : clean;
    }

    public static String normalizeStationGroupName(String name) {
        if (name == null) return "";
        String stripped = GROUP_SUFFIX.matcher(name.trim()).replaceAll("").trim();
        stripped = stripped.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return stripped;
    }

    public static boolean matchesFilter(String codec, int bitrateKbps, boolean hls,
                                        String codecFilter, int minBitrateKbps) {
        if (minBitrateKbps > 0 && bitrateKbps < minBitrateKbps) {
            return false;
        }
        if (codecFilter == null || codecFilter.trim().isEmpty() || "ALL".equalsIgnoreCase(codecFilter.trim())) {
            return true;
        }
        String want = codecFilter.trim().toUpperCase(Locale.ROOT);
        if ("HLS".equals(want)) {
            return hls;
        }
        String norm = normalizeCodec(codec, null);
        if ("AAC".equals(want)) {
            return "AAC".equals(norm) || "AAC+".equals(norm);
        }
        if ("OGG".equals(want)) {
            return "OGG".equals(norm) || "OPUS".equals(norm);
        }
        return want.equals(norm);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof StreamQuality)) return false;
        StreamQuality that = (StreamQuality) o;
        return bitrateKbps == that.bitrateKbps
                && sampleRateHz == that.sampleRateHz
                && channelCount == that.channelCount
                && verified == that.verified
                && hlsAdaptive == that.hlsAdaptive
                && codec.equals(that.codec);
    }

    @Override
    public int hashCode() {
        int result = codec.hashCode();
        result = 31 * result + bitrateKbps;
        result = 31 * result + sampleRateHz;
        result = 31 * result + channelCount;
        result = 31 * result + (verified ? 1 : 0);
        result = 31 * result + (hlsAdaptive ? 1 : 0);
        return result;
    }
}
