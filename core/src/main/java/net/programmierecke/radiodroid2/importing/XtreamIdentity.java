/*
 * Ported from RadioDroid (radiodroid-modern) importing/XtreamIdentity.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.importing;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/** Provider + channel identity, independent of the account password or stream container. */
public final class XtreamIdentity {
    private XtreamIdentity() {}

    public static String uuid(String baseUrl, String streamId) {
        String provider = provider(baseUrl);
        if (provider.isEmpty() || streamId == null || streamId.isEmpty()) return "";
        return UUID.nameUUIDFromBytes(("radiodroid-xtream:" + provider + "|" + streamId)
                .getBytes(StandardCharsets.UTF_8)).toString();
    }

    public static String provider(String address) {
        if (address == null) return "";
        try {
            URI uri = new URI(address.trim());
            if (uri.getHost() == null) return "";
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            int live = path.indexOf("/live/");
            if (live >= 0) path = path.substring(0, live);
            while (path.endsWith("/")) path = path.substring(0, path.length() - 1);
            int port = uri.getPort();
            if (port == 80 || port == 443) port = -1;
            return uri.getHost().toLowerCase(Locale.US) + (port < 0 ? "" : ":" + port) + path;
        } catch (URISyntaxException e) {
            return "";
        }
    }
}
