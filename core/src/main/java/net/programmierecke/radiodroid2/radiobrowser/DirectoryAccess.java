/*
 * Ported from RadioDroid (radiodroid-modern) radiobrowser/DirectoryAccess.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.radiobrowser;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The rules of the way the app asks the radio browser for something.
 *
 * <p>This class is the single place that decides</p>
 *
 * <ul>
 *   <li>which mirror is asked,</li>
 *   <li>how many mirrors are asked at most for one question,</li>
 *   <li>what happens with a mirror that does not answer,</li>
 *   <li>and what the app shows when the directory cannot be reached at all.</li>
 * </ul>
 *
 * <p>A mirror that does not answer is remembered by the {@link MirrorCircuit}
 * and is left alone for a while, so a broken mirror is not asked again for
 * every single question of the app. When every mirror is in its pause, the
 * network is not asked at all and the answer of the last time is used, so the
 * directory of the app stays usable while the directory of the radio browser
 * is gone.</p>
 *
 * <p>Two questions with the same key are answered by one question of the
 * network, so that two screens that ask for the same thing at the same time
 * do not load the free service of other people twice.</p>
 *
 * <p>The class is pure Java without any Android dependency, so the rules can
 * be checked in a unit test instead of being discovered on a broken
 * network.</p>
 */
public final class DirectoryAccess {

    /** How many mirrors are asked at most for one question. */
    public static final int DEFAULT_MAX_ATTEMPTS = 3;

    /** The time of the app, so the rules can be checked in a unit test. */
    public interface Clock {
        /**
         * The time of the app.
         *
         * @return the time in milliseconds.
         */
        long now();
    }

    /** One question to one mirror of the directory. */
    public interface Question {
        /**
         * Asks one mirror.
         *
         * @param mirror the host name of the mirror.
         * @return the answer of the mirror.
         * @throws Exception when the mirror could not be reached.
         */
        @NotNull
        Result ask(@NotNull String mirror) throws Exception;
    }

    /**
     * The answer of one mirror.
     *
     * <p>The answer and the health of the mirror are two different things. A
     * mirror that answers that it does not know a station is a healthy
     * mirror, and only a mirror that does not answer at all is a broken
     * mirror.</p>
     */
    public static final class Result {

        private final String body;
        private final boolean broken;
        private final boolean incomplete;

        /**
         * @param body   the text of the answer, may be null when the mirror
         *               has nothing to say.
         * @param broken true when the mirror did not answer at all.
         */
        public Result(@Nullable String body, boolean broken) {
            this(body, broken, false);
        }

        public Result(@Nullable String body, boolean broken, boolean incomplete) {
            this.body = body;
            this.broken = broken;
            this.incomplete = incomplete;
        }

        /**
         * The text of the answer.
         *
         * @return the text, may be null when the mirror has nothing to say.
         */
        @Nullable
        public String getBody() {
            return body;
        }

        /**
         * Did the mirror fail to answer?
         *
         * @return true when the mirror is broken.
         */
        public boolean isBroken() {
            return broken;
        }
    }

    /** The answer that was kept from the last time the directory answered. */
    public interface Cached {
        /**
         * The kept answer.
         *
         * @return the answer, or null when there is none.
         */
        @Nullable
        String cached();
    }

    /** The answer of the directory and where it came from. */
    public static final class Answer {

        private final String mirror;
        private final String body;
        private final boolean fromCache;
        private final int attempts;
        private final int failures;

        Answer(String mirror, String body, boolean fromCache, int attempts,
               int failures) {
            this.mirror = mirror;
            this.body = body;
            this.fromCache = fromCache;
            this.attempts = attempts;
            this.failures = failures;
        }

        /**
         * The mirror that answered.
         *
         * @return the host name, or null when the answer came from the cache.
         */
        @Nullable
        public String getMirror() {
            return mirror;
        }

        /**
         * The answer itself.
         *
         * @return the answer of the directory, may be null when the mirror
         *         answered that it has nothing to say.
         */
        @Nullable
        public String getBody() {
            return body;
        }

        /**
         * Did the answer come from the cache of the app?
         *
         * @return true when the directory could not be reached.
         */
        public boolean isFromCache() {
            return fromCache;
        }

        /**
         * How many mirrors were asked.
         *
         * @return the number of the attempts.
         */
        public int getAttempts() {
            return attempts;
        }

        /**
         * How many mirrors did not answer.
         *
         * @return the number of the failures.
         */
        public int getFailures() {
            return failures;
        }
    }

    private final MirrorCircuit circuit;
    private final RequestGate gate;
    private final int maxAttempts;
    private final Clock clock;

    public DirectoryAccess(MirrorCircuit circuit, RequestGate gate, int maxAttempts,
                           Clock clock) {
        this.circuit = circuit;
        this.gate = gate;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.clock = clock;
    }

    /**
     * Asks the directory.
     *
     * @param key     what the question is about, e.g. the path and the
     *                parameters of the request. Two questions with the same
     *                key are answered by one question of the network.
     * @param mirrors the mirrors that may be asked.
     * @param question the question that is put to one mirror.
     * @param cached  the answer that was kept from the last time.
     * @return the answer, or null when the directory could not be reached and
     *         there is no kept answer either.
     */
    @Nullable
    public Answer ask(@NotNull String key, @NotNull List<String> mirrors,
                      @NotNull Question question, @NotNull Cached cached) {
        try {
            return gate.call(key, () -> askOnce(mirrors, question, cached));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private Answer askOnce(@NotNull List<String> mirrors, @NotNull Question question,
                           @NotNull Cached cached) {
        List<String> candidates = circuit.order(mirrors, clock.now());
        int attempts = 0;
        int failures = 0;

        for (String mirror : candidates) {
            if (attempts >= maxAttempts) {
                break;
            }
            // A mirror that is in its pause is not asked. When every mirror is
            // in its pause, the network is not asked at all.
            if (!circuit.allows(mirror, clock.now())) {
                continue;
            }
            attempts++;

            Result result;
            try {
                result = question.ask(mirror);
            } catch (Exception e) {
                result = new Result(null, true);
            }

            if (!result.isBroken()) {
                // The mirror answered. It does not matter whether it has
                // something to say: a mirror that knows nothing about a
                // station is a healthy mirror, and it must not be put into
                // its pause.
                circuit.onSuccess(mirror, clock.now());
                if (result.incomplete) continue;
                return new Answer(mirror, result.getBody(), false, attempts, failures);
            }

            failures++;
            circuit.onFailure(mirror, clock.now());
        }

        // The directory could not be reached. The answer of the last time is
        // better than nothing, so the app stays usable during an outage.
        String kept = cached.cached();
        if (kept != null) {
            return new Answer(null, kept, true, attempts, failures);
        }
        return null;
    }

    /**
     * The memory of the mirrors that did not answer.
     *
     * @return the circuit.
     */
    @NotNull
    public MirrorCircuit getCircuit() {
        return circuit;
    }
}
