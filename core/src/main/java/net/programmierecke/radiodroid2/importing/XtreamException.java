/*
 * Ported from RadioDroid (radiodroid-modern) importing/XtreamException.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 */
package net.programmierecke.radiodroid2.importing;

import java.io.IOException;

/** Safe diagnostic categories. Never includes a provider response, account, or URL. */
public final class XtreamException extends IOException {
    public enum Kind { HTTP, NETWORK, RESPONSE }
    public final Kind kind;
    public final int httpStatus;

    public XtreamException(Kind kind, int httpStatus) {
        super("Xtream " + kind.name() + (httpStatus > 0 ? " " + httpStatus : ""));
        this.kind = kind;
        this.httpStatus = httpStatus;
    }
}
