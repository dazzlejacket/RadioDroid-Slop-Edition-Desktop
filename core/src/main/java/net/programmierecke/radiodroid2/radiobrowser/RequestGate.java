/*
 * Ported from RadioDroid (radiodroid-modern) radiobrowser/RequestGate.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.radiobrowser;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * The questions of the radio browser that are already on their way.
 *
 * <p>Two screens may ask the directory for the same thing at the same time:
 * the search of the app and the tree of the car, or the import of a playlist
 * and the list of the stations. The answer is the same for both, so the
 * second question waits for the answer of the first one instead of asking the
 * network of the directory a second time.</p>
 *
 * <p>The class is pure Java without any Android dependency, so the behaviour
 * can be checked in a unit test.</p>
 */
public final class RequestGate {

    /** The work that is done once for a question. */
    public interface Work<T> {
        /**
         * Does the work.
         *
         * @return the answer, may be null.
         * @throws Exception when the work did not succeed.
         */
        @Nullable
        T run() throws Exception;
    }

    /** One question that is on its way. */
    private static final class Slot<T> {
        private boolean done;
        private T value;
        private Exception failure;

        synchronized void complete(T value, Exception failure) {
            this.value = value;
            this.failure = failure;
            this.done = true;
            notifyAll();
        }

        @Nullable
        synchronized T await() throws Exception {
            while (!done) {
                wait();
            }
            if (failure != null) {
                throw failure;
            }
            return value;
        }
    }

    private final Map<String, Slot<?>> slots = new HashMap<>();

    /**
     * Does the work once for every question with the same key.
     *
     * <p>The first caller with a key does the work, every other caller with
     * the same key waits for it and gets the same answer.</p>
     *
     * @param key  what the question is about, e.g. the path and the parameters
     *             of the request.
     * @param work the work that is done once.
     * @return the answer of the work, may be null.
     * @throws Exception when the work did not succeed.
     */
    @Nullable
    public <T> T call(@NotNull String key, @NotNull Work<T> work) throws Exception {
        Slot<T> slot;
        boolean owner = false;
        synchronized (slots) {
            @SuppressWarnings("unchecked")
            Slot<T> known = (Slot<T>) slots.get(key);
            slot = known;
            if (slot == null) {
                slot = new Slot<>();
                slots.put(key, slot);
                owner = true;
            }
        }

        if (!owner) {
            return slot.await();
        }

        T value = null;
        Exception failure = null;
        try {
            value = work.run();
        } catch (Exception e) {
            failure = e;
        } finally {
            // The slot is closed in every case, so a waiter never waits for
            // ever, not even when the work threw something that is not an
            // exception.
            slot.complete(value, failure);
            synchronized (slots) {
                slots.remove(key);
            }
        }
        if (failure != null) {
            throw failure;
        }
        return value;
    }

    /**
     * How many questions are on their way.
     *
     * @return the number of the questions.
     */
    public synchronized int openQuestions() {
        return slots.size();
    }
}
