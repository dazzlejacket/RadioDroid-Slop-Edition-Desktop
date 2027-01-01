package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import okhttp3.HttpUrl;

/** Dispatch only documented response shapes. Parsers never normalize song text. */
public final class DiscoveryParsers {
    private DiscoveryParsers() { }

    public static boolean supports(String kind) {
        return "icecast".equals(kind) || "shoutcast".equals(kind)
                || "azuracast".equals(kind) || "infomaniak".equals(kind) || "kexp".equals(kind)
                || "instant-audio".equals(kind) || "shoutcast-json".equals(kind)
                || "chirp".equals(kind) || "kcrw".equals(kind)
                || "json-path".equals(kind) || "securenet-playlist".equals(kind)
                || "spinitron".equals(kind) || "npr-composer".equals(kind)
                || "npr-cadence".equals(kind) || "wfmu".equals(kind)
                || "the-current".equals(kind) || "koop-dubbletrack".equals(kind);
    }

    public static DiscoveryTrack parse(String kind, String type, String body, HttpUrl stream,
                                       String identity, long now) {
        return parse(kind, type, body, stream, identity, now, null);
    }

    public static DiscoveryTrack parse(String kind, String type, String body, HttpUrl stream,
                                       String identity, long now, org.json.JSONObject config) {
        if (body == null || body.length() > 524288 || type == null) return null;
        String mime = type.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        try {
            DiscoveryTrack track;
            if ("shoutcast".equals(kind)) {
                if (!mime.equals("text/xml") && !mime.equals("application/xml")) return null;
                track = ShoutcastStatusParser.parse(body, stream);
            } else if ("securenet-playlist".equals(kind)) {
                if (!mime.equals("text/xml") && !mime.equals("application/xml")) return null;
                track = SecureNetPlaylistParser.parse(body, stream);
            } else if ("spinitron".equals(kind)) {
                if (!mime.equals("application/javascript") && !mime.equals("text/javascript")
                        && !mime.equals("text/html")) return null;
                track = SpinitronParser.parse(config, body, now);
            } else if ("npr-composer".equals(kind)) {
                if (!mime.equals("application/json") && !mime.endsWith("+json")) return null;
                track = NprComposerParser.parse(config, body, now);
            } else if ("npr-cadence".equals(kind)) {
                if (!mime.equals("application/json") && !mime.endsWith("+json")) return null;
                track = NprCadenceParser.parse(config, body, now);
            } else if ("wfmu".equals(kind)) {
                if (!mime.equals("application/json") && !mime.endsWith("+json")) return null;
                WfmuNowPlaying nowPlaying = WfmuNowPlaying.parse(body);
                track = nowPlaying == null ? null : nowPlaying.track();
            } else if ("the-current".equals(kind)) {
                if (!mime.equals("text/html") && !mime.equals("application/json") && !mime.endsWith("+json")) {
                    return null;
                }
                track = TheCurrentPlaylistParser.parseCurrent(body, now);
            } else if ("json-path".equals(kind)) {
                if (config == null) return null;
                boolean jsonString = config.optBoolean("jsonString", false);
                boolean jsonLabeledHtml = config.optBoolean("jsonLabeledHtml", false)
                        && mime.equals("text/html");
                if (!mime.equals("application/json") && !mime.endsWith("+json")
                        && !jsonLabeledHtml
                        && !(jsonString && (mime.equals("text/plain")
                            || mime.equals("application/javascript") || mime.equals("text/javascript")))) {
                    return null;
                }
                track = JsonPathStationParser.parse(config, body, now);
            } else {
                if (!mime.equals("application/json") && !mime.endsWith("+json")) return null;
                track = "shoutcast-json".equals(kind) ? ShoutcastJsonParser.status(body, stream)
                        : "icecast".equals(kind) ? IcecastStatusParser.parse(body, stream)
                        : "instant-audio".equals(kind) ? InstantAudioSource.parse(body, identity)
                        : PlatformStatusParser.parse(kind, body, stream, identity, now);
            }
            return track != null && track.fresh(now) ? track : null;
        } catch (Exception invalidPayload) {
            return null;
        }
    }

    public static long timestamp(String text) {
        for (String format : new String[] {"yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
                "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd HH:mm:ss.SSSXXX",
                "yyyy-MM-dd HH:mm:ssXXX", "dd/MMM/yyyy:HH:mm:ss Z"}) {
            SimpleDateFormat parser = new SimpleDateFormat(format, Locale.US);
            parser.setLenient(false);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));
            ParsePosition pos = new ParsePosition(0);
            Date result = parser.parse(text, pos);
            if (result != null && pos.getIndex() == text.length()) return result.getTime();
        }
        return 0;
    }

    static String text(org.json.JSONObject object, String key) {
        Object value = object.opt(key);
        return value instanceof String ? (String) value : "";
    }
}
