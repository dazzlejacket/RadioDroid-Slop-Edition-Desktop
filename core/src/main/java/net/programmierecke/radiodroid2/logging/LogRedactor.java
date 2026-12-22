/*
 * Ported from RadioDroid (radiodroid-modern) logging/LogRedactor.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains
 * annotations; every redaction rule is unchanged.
 */
package net.programmierecke.radiodroid2.logging;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Takes the secrets out of the lines of the log.
 *
 * <p>The log of the app is meant to be read by somebody else, so it must not
 * carry the account of the user, the key of a service or the address of the
 * server of the user. The lines of the app carry all of that: a stream URL
 * has the token of the subscription in it, an Xtream address has the name of
 * the account and the password in it, and a call of the HTTP client has the
 * key of the service in the query.</p>
 *
 * <p>This class takes those parts out and puts the marker
 * {@link #REDACTED} in their place. The scheme and the host of an address
 * are kept, so it is still possible to see which server was talked to.</p>
 *
 * <p>The class is plain Java without any platform dependency, so the rules
 * around it can be checked in a unit test. It never throws on a text that is
 * null or empty, it is fast enough for every line of the log, and it is
 * idempotent: a line that was already redacted stays the same.</p>
 */
public final class LogRedactor {

    /** The marker that stands for a secret that was taken out. */
    public static final String REDACTED = "<redacted>";

    /** The shortest run of characters that is treated as a token. */
    private static final int MIN_TOKEN_LENGTH = 24;

    /**
     * The names of the parameters that carry a secret. They are used in the
     * shapes {@code name=value}, {@code name:value} and {@code "name":"value"}.
     */
    private static final String SECRET_NAMES =
            "access[_-]?token|refresh[_-]?token|client[_-]?secret|api[_-]?key|apikey"
                    + "|authorization|sessionid|session|subscription|signature|password"
                    + "|passwd|username|secret|token|auth|login|pass|pwd|key|sig|user";

    /**
     * An address: the scheme, the optional name of the account, the host, the
     * optional port and the rest of it (the path, the query and the fragment).
     */
    private static final Pattern URL = Pattern.compile(
            "(?i)\\b([a-z][a-z0-9+.\\-]*)://(?:([^\\s/?#@]*)@)?([^\\s/?#:]+)(?::(\\d{1,5}))?"
                    + "((?:[^\\s]*[^\\s.,;:!?)\\]}])?)");

    /** The address of a mailbox. */
    private static final Pattern EMAIL = Pattern.compile(
            "(?i)[A-Z0-9._%+\\-]+@[A-Z0-9.\\-]+\\.[A-Z]{2,}");

    /** An address of a network that is not reachable from the outside. */
    private static final Pattern PRIVATE_IP = Pattern.compile(
            "(?<![\\d.])(?:10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}"
                    + "|192\\.168\\.\\d{1,3}\\.\\d{1,3}"
                    + "|172\\.(?:1[6-9]|2\\d|3[01])\\.\\d{1,3}\\.\\d{1,3}"
                    + "|127\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}"
                    + "|169\\.254\\.\\d{1,3}\\.\\d{1,3}"
                    + "|0\\.0\\.0\\.0)(?![\\d.])");

    /** A secret in a text that looks like JSON: {@code "password": "hunter2"}. */
    private static final Pattern JSON_SECRET = Pattern.compile(
            "(?i)(\"(" + SECRET_NAMES + ")\"\\s*:\\s*\")([^\"]*)(\")");

    /** A secret in a pair: {@code api_key=abc123}. */
    private static final Pattern EQUALS_SECRET = Pattern.compile(
            "(?i)\\b(" + SECRET_NAMES + ")\\b(\\s*=\\s*)([^\\s&,;\"'\\]}]*)");

    /** A secret in a pair without an equal sign: {@code password: hunter2}. */
    private static final Pattern COLON_SECRET = Pattern.compile(
            "(?i)\\b(" + SECRET_NAMES + ")\\b(\\s*:\\s*)([^\\s,;\"']+)");

    private LogRedactor() {
    }

    /**
     * Takes the secrets out of a line of the log.
     *
     * @param message the text of the line, may be null
     * @return the text without the secrets, an empty text when there was none
     */
    @NotNull
    public static String redact(@Nullable String message) {
        return redact(message, null);
    }

    /**
     * Takes the secrets out of a line of the log.
     *
     * <p>The tag of the line is the name of a class of the app, so it is no
     * secret and it is never taken out of the text. It is used to keep the
     * rules from hitting it, when the name of the class looks like a token.</p>
     *
     * @param message the text of the line, may be null
     * @param tag     the tag of the line, may be null
     * @return the text without the secrets, an empty text when there was none
     */
    @NotNull
    public static String redact(@Nullable String message, @Nullable String tag) {
        if (message == null || message.isEmpty()) {
            return "";
        }
        if (!hasSecretShape(message)) {
            // The fast path of the log: most of the lines have nothing to
            // take out, so they are handed back as they are.
            return message;
        }
        String text = redactUrls(message);
        text = redactEmails(text);
        text = redactPrivateIps(text);
        text = redactSecrets(text);
        text = redactTokens(text, tag);
        return text;
    }

    /**
     * Takes the secrets out of the tag of a line.
     *
     * <p>The tag of a line is the name of a class of the app, so it is
     * normally nothing but a word. A tag that carries an address or an
     * account is shortened anyway, but a long word that looks like a token is
     * kept, so the name of the class stays readable.</p>
     *
     * @param tag the tag of the line, may be null
     * @return the tag without the secrets, an empty text when there was none
     */
    @NotNull
    public static String redactTag(@Nullable String tag) {
        if (tag == null || tag.isEmpty()) {
            return "";
        }
        if (!hasSecretShape(tag)) {
            return tag;
        }
        String text = redactUrls(tag);
        text = redactEmails(text);
        text = redactPrivateIps(text);
        text = redactSecrets(text);
        return text;
    }

    /**
     * Whether the text can hold a secret at all.
     *
     * <p>The check is cheap and it keeps the rules away from the lines that
     * are nothing but a sentence.</p>
     *
     * @param text the text of a line
     * @return true when a rule has to look at the text
     */
    private static boolean hasSecretShape(String text) {
        boolean digit = false;
        boolean dot = false;
        int run = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '@' || c == '=' || c == ':' || c == '/' || c == '"') {
                return true;
            }
            if (c >= '0' && c <= '9') {
                digit = true;
            } else if (c == '.') {
                dot = true;
            }
            if (isLetterOrDigit(c)) {
                run++;
                if (run >= MIN_TOKEN_LENGTH) {
                    return true;
                }
            } else {
                run = 0;
            }
        }
        // An address of a network is written with digits and dots.
        return digit && dot;
    }

    /**
     * Shortens every address of the text to its scheme and its host.
     *
     * <p>The name of the account, the path, the query and the fragment of an
     * address are dropped, because they carry the token of a subscription or
     * the key of a service.</p>
     */
    private static String redactUrls(String text) {
        Matcher matcher = URL.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        StringBuffer out = new StringBuffer(text.length());
        do {
            String scheme = matcher.group(1);
            String host = matcher.group(3);
            String port = matcher.group(4);
            String tail = matcher.group(5);
            StringBuilder replacement = new StringBuilder(scheme.length() + host.length() + 16);
            replacement.append(scheme).append("://").append(host);
            if (port != null && !port.isEmpty()) {
                replacement.append(':').append(port);
            }
            if (tail != null && !tail.isEmpty() && !"/".equals(tail)) {
                replacement.append('/').append(REDACTED);
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement.toString()));
        } while (matcher.find());
        matcher.appendTail(out);
        return out.toString();
    }

    /** Takes every address of a mailbox out of the text. */
    private static String redactEmails(String text) {
        Matcher matcher = EMAIL.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        StringBuffer out = new StringBuffer(text.length());
        do {
            matcher.appendReplacement(out, Matcher.quoteReplacement(REDACTED));
        } while (matcher.find());
        matcher.appendTail(out);
        return out.toString();
    }

    /** Takes every address of a private network out of the text. */
    private static String redactPrivateIps(String text) {
        Matcher matcher = PRIVATE_IP.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        StringBuffer out = new StringBuffer(text.length());
        do {
            matcher.appendReplacement(out, Matcher.quoteReplacement(REDACTED));
        } while (matcher.find());
        matcher.appendTail(out);
        return out.toString();
    }

    /** Takes every named secret out of the text. */
    private static String redactSecrets(String text) {
        String result = redactJsonSecrets(text);
        result = redactEqualsSecrets(result);
        result = redactColonSecrets(result);
        return result;
    }

    /** Takes the secrets out of a text that looks like JSON. */
    private static String redactJsonSecrets(String text) {
        Matcher matcher = JSON_SECRET.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        StringBuffer out = new StringBuffer(text.length());
        do {
            String replacement = matcher.group(1) + REDACTED + matcher.group(4);
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        } while (matcher.find());
        matcher.appendTail(out);
        return out.toString();
    }

    /** Takes the secrets out of the pairs that use an equal sign. */
    private static String redactEqualsSecrets(String text) {
        Matcher matcher = EQUALS_SECRET.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        StringBuffer out = new StringBuffer(text.length());
        do {
            String replacement = matcher.group(1) + matcher.group(2) + REDACTED;
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        } while (matcher.find());
        matcher.appendTail(out);
        return out.toString();
    }

    /** Takes the secrets out of the pairs that use a colon. */
    private static String redactColonSecrets(String text) {
        Matcher matcher = COLON_SECRET.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        StringBuffer out = new StringBuffer(text.length());
        do {
            String replacement = matcher.group(1) + matcher.group(2) + REDACTED;
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        } while (matcher.find());
        matcher.appendTail(out);
        return out.toString();
    }

    /**
     * Takes the long runs of random looking characters out of the text.
     *
     * <p>A run of at least {@link #MIN_TOKEN_LENGTH} characters is a token
     * when it is written in hexadecimal or when it carries both a digit and a
     * letter. A word of the language and the identifier of a station (a UUID)
     * are not touched, because they are shorter or because they carry a
     * hyphen.</p>
     *
     * @param text the text of a line
     * @param tag  the tag of the line, may be null. The tag belongs to the
     *             app, so it is never taken out.
     */
    private static String redactTokens(String text, @Nullable String tag) {
        int length = text.length();
        int index = 0;
        int copied = 0;
        StringBuilder out = null;
        while (index < length) {
            if (!isLetterOrDigit(text.charAt(index))) {
                index++;
                continue;
            }
            int start = index;
            while (index < length && isLetterOrDigit(text.charAt(index))) {
                index++;
            }
            int run = index - start;
            if (run < MIN_TOKEN_LENGTH) {
                continue;
            }
            if (!looksLikeToken(text, start, run)) {
                continue;
            }
            if (tag != null && run == tag.length() && text.regionMatches(start, tag, 0, run)) {
                continue;
            }
            if (out == null) {
                out = new StringBuilder(length);
            }
            out.append(text, copied, start);
            out.append(REDACTED);
            copied = index;
        }
        if (out == null) {
            return text;
        }
        out.append(text, copied, length);
        return out.toString();
    }

    /**
     * Whether a run of characters looks like a token instead of a word.
     *
     * @param text  the text of a line
     * @param start where the run begins
     * @param length the number of characters of the run
     * @return true when the run is a token
     */
    private static boolean looksLikeToken(String text, int start, int length) {
        boolean hex = true;
        boolean digit = false;
        boolean letter = false;
        boolean upper = true;
        for (int i = start; i < start + length; i++) {
            char c = text.charAt(i);
            if (!isHexDigit(c)) {
                hex = false;
            }
            if (c >= '0' && c <= '9') {
                digit = true;
                upper = false;
            } else if (c >= 'A' && c <= 'Z') {
                letter = true;
            } else {
                letter = true;
                upper = false;
            }
        }
        if (hex) {
            return true;
        }
        if (digit && letter) {
            return true;
        }
        // A run of capital letters is the shape of a key in base32.
        return letter && upper;
    }

    private static boolean isLetterOrDigit(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    private static boolean isHexDigit(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }
}
