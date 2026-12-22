/*
 * Ported from RadioDroid (radiodroid-modern)
 * station/live/metadata/srm/SrmAudioTap.java (SRM phase, 2026-12).
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: the PCM arrives from a libVLC audio callback that is
 * already mono PCM16 at the requested rate, so the tap only accumulates the
 * armed window. The bounded, non-blocking arm/take/cancel rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.srm;

import java.util.Arrays;
import java.util.concurrent.locks.ReentrantLock;

/** A bounded, nonblocking PCM sink that arms only for an explicit SRM window. */
public final class SrmPcmTap {

    /** How long one fingerprint window is. */
    public static final int SECONDS = 12;

    private final ReentrantLock lock = new ReentrantLock();
    private volatile boolean armed;
    private int rate, count;
    private long start;
    private short[] pcm;
    private Window ready;

    /** One filled window of mono PCM16 audio. */
    public static final class Window {
        public final short[] pcm;
        public final int rate;
        public final long start, end;

        Window(short[] pcm, int rate, long start) {
            this.pcm = pcm;
            this.rate = rate;
            this.start = start;
            this.end = start + SECONDS * 1000L;
        }
    }

    /**
     * Prepares the next window. Returns false when a window is already armed
     * or waiting, or when the audio format is not usable.
     */
    public boolean arm(int sampleRate) {
        lock.lock();
        try {
            if (armed || ready != null || sampleRate < 8000 || sampleRate > 192000) return false;
            rate = sampleRate;
            pcm = new short[rate * SECONDS];
            count = 0;
            armed = true;
            return true;
        } finally {
            lock.unlock();
        }
    }

    /** Feeds mono PCM16 samples from the audio callback. Never blocks. */
    public void feed(short[] samples, int offset, int length) {
        if (!armed || !lock.tryLock()) return;
        try {
            if (!armed) return;
            if (count == 0) start = System.nanoTime() / 1_000_000L;
            int position = offset;
            int end = Math.min(samples.length, offset + length);
            while (position < end && count < pcm.length) {
                pcm[count++] = samples[position++];
            }
            if (count == pcm.length) {
                ready = new Window(pcm, rate, start);
                pcm = null;
                armed = false;
            }
        } finally {
            lock.unlock();
        }
    }

    /** Takes the finished window, or null when none is ready. */
    public Window take() {
        lock.lock();
        try {
            Window window = ready;
            ready = null;
            return window;
        } finally {
            lock.unlock();
        }
    }

    /** Drops every armed or waiting window and zeroes its audio. */
    public void cancel() {
        lock.lock();
        try {
            armed = false;
            if (pcm != null) Arrays.fill(pcm, (short) 0);
            if (ready != null) Arrays.fill(ready.pcm, (short) 0);
            pcm = null;
            ready = null;
        } finally {
            lock.unlock();
        }
    }
}
