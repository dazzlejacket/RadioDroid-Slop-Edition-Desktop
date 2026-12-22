/*
 * Desktop diagnostics log for RadioDroid Desktop.
 *
 * Modeled on RadioDroid's logging/AppLog + LogRingBuffer + Diagnostics
 * (radiodroid-modern, GPL-3.0): every captured line passes LogRedactor, the
 * ring buffer keeps a bounded tail, the level decides how much is captured,
 * and Diagnostics.summary writes one sorted, redacted DIAG line.
 *
 * GPL-3.0. See LICENCE.
 */
package net.programmierecke.radiodroid2.logging;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * The in-app log: a redacted, bounded ring buffer of the app's own lines.
 *
 * <p>The rules are plain Java without any platform dependency, so they can be
 * checked in a unit test.</p>
 */
public final class DiagnosticsLog {

    /** How much of the log is kept, like RadioDroid's ring buffer. */
    public static final int CAPACITY = 2000;

    public enum Level {
        OFF(0), NORMAL(1), VERBOSE(2), ALL(3);

        public final int rank;

        Level(int rank) {
            this.rank = rank;
        }

        public static Level fromName(@Nullable String name) {
            if (name != null) {
                for (Level level : values()) {
                    if (level.name().equalsIgnoreCase(name.trim())) {
                        return level;
                    }
                }
            }
            return NORMAL;
        }
    }

    public enum Severity {
        DEBUG, INFO, WARN, ERROR
    }

    /** One captured line of the log. */
    public static final class Entry {
        public final long timestampMillis;
        public final Severity severity;
        public final String tag;
        public final String message;

        Entry(long timestampMillis, Severity severity, String tag, String message) {
            this.timestampMillis = timestampMillis;
            this.severity = severity;
            this.tag = tag;
            this.message = message;
        }

        @NotNull
        public String formatted() {
            String stamp = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
                    .format(new Date(timestampMillis));
            return stamp + " " + severity + "/" + tag + ": " + message;
        }
    }

    private final List<Entry> ring = new ArrayList<>();
    private volatile Level level = Level.NORMAL;

    /** How much of the log is captured; Off keeps nothing. */
    public void setLevel(@NotNull Level level) {
        this.level = level == null ? Level.NORMAL : level;
    }

    public Level getLevel() {
        return level;
    }

    /**
     * Captures one line. The message and the tag are redacted before they
     * enter the buffer; Off captures nothing.
     */
    public void log(@NotNull Severity severity, @Nullable String tag, @Nullable String message) {
        if (level == Level.OFF) {
            return;
        }
        if (level == Level.NORMAL && severity == Severity.DEBUG) {
            return;
        }
        String safeTag = LogRedactor.redactTag(tag);
        String safeMessage = LogRedactor.redact(message, tag);
        synchronized (ring) {
            ring.add(new Entry(System.currentTimeMillis(), severity,
                    safeTag.isEmpty() ? "RadioDroid" : safeTag, safeMessage));
            while (ring.size() > CAPACITY) {
                ring.remove(0);
            }
        }
    }

    /** One redacted INFO line, as AppLog.i does. */
    public void info(@Nullable String tag, @Nullable String message) {
        log(Severity.INFO, tag, message);
    }

    /** One redacted WARN line, as AppLog.w does. */
    public void warn(@Nullable String tag, @Nullable String message) {
        log(Severity.WARN, tag, message);
    }

    /** One redacted ERROR line, as AppLog.e does. */
    public void error(@Nullable String tag, @Nullable String message) {
        log(Severity.ERROR, tag, message);
    }

    /**
     * Writes one DIAG line: {@code DIAG what=<what> <key>=<value> ...} with
     * the keys sorted and every value redacted, exactly as RadioDroid's
     * Diagnostics.summary does.
     */
    public void summary(@Nullable String tag, @NotNull String what,
                        @Nullable Map<String, String> values) {
        TreeMap<String, String> sorted = new TreeMap<>();
        if (values != null) {
            for (Map.Entry<String, String> entry : values.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                String key = entry.getKey().trim().replace(' ', '_');
                if (key.isEmpty()) {
                    continue;
                }
                sorted.put(key, entry.getValue());
            }
        }
        StringBuilder line = new StringBuilder("DIAG what=").append(what.trim().replace(' ', '_'));
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            String value = LogRedactor.redact(entry.getValue(), entry.getKey())
                    .replace('\n', ' ').replace('\r', ' ');
            line.append(' ').append(entry.getKey()).append('=').append(value);
        }
        info(tag == null ? "Diag" : tag, line.toString());
    }

    /** The captured lines, newest first, at most [max]. */
    @NotNull
    public List<Entry> snapshotNewestFirst(int max) {
        synchronized (ring) {
            int from = Math.max(0, ring.size() - Math.max(0, max));
            List<Entry> result = new ArrayList<>(ring.size() - from);
            for (int i = ring.size() - 1; i >= from; i--) {
                result.add(ring.get(i));
            }
            return result;
        }
    }

    /** The whole buffer as one text, oldest first, for sharing. */
    @NotNull
    public String shareText() {
        StringBuilder builder = new StringBuilder();
        synchronized (ring) {
            for (Entry entry : ring) {
                builder.append(entry.formatted()).append('\n');
            }
        }
        return builder.toString();
    }

    public int size() {
        synchronized (ring) {
            return ring.size();
        }
    }

    /** Removes every captured line. */
    public void clear() {
        synchronized (ring) {
            ring.clear();
        }
    }
}
