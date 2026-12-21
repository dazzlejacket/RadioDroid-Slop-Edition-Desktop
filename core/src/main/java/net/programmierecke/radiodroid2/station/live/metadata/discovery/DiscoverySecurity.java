/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/DiscoverySecurity.java
 * and http/NetworkGuard.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: NetworkGuard is folded into this class so the discovery
 * package stays self-contained; address rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.net.InetAddress;
import java.util.Locale;

import okhttp3.HttpUrl;

/** No credentials or private destinations may enter automatic discovery. */
public final class DiscoverySecurity {
    private DiscoverySecurity() {
    }

    public static boolean allowedUrl(HttpUrl url) {
        if (url == null || !url.username().isEmpty() || !url.password().isEmpty()
                || url.encodedQuery() != null || url.fragment() != null) return false;
        String host = url.host().toLowerCase(Locale.ROOT);
        return host.contains(".") && !host.endsWith(".local") && !host.endsWith(".localhost")
                && !host.endsWith(".internal") && !host.endsWith(".lan");
    }

    public static boolean allowedHost(HttpUrl url) {
        if (url == null || !url.username().isEmpty() || !url.password().isEmpty()
                || url.fragment() != null) return false;
        String host = url.host().toLowerCase(Locale.ROOT);
        return host.contains(".") && !host.endsWith(".local") && !host.endsWith(".localhost")
                && !host.endsWith(".internal") && !host.endsWith(".lan");
    }

    public static boolean publicAddress(InetAddress address) {
        if (address == null) return false;
        if (address.isAnyLocalAddress() || address.isLoopbackAddress()
                || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 16) {
            return (bytes[0] & 0xe0) == 0x20 && !((bytes[0] & 255) == 0x20
                    && (bytes[1] & 255) == 1 && (bytes[2] & 255) == 0x0d
                    && (bytes[3] & 255) == 0xb8);
        }
        int a = bytes[0] & 255, b = bytes[1] & 255;
        return a != 0 && a != 10 && a != 127 && a < 224
                && !(a == 100 && b >= 64 && b <= 127)
                && !(a == 169 && b == 254) && !(a == 172 && b >= 16 && b <= 31)
                && !(a == 192 && (b == 168 || b == 0 || b == 2))
                && !(a == 198 && (b == 18 || b == 19 || b == 51))
                && !(a == 203 && b == 0);
    }
}
