package net.programmierecke.radiodroid2.desktop

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VolumeUpdateDispatcherTest {
    @Test
    fun theFirstWriteIsImmediateAndTheNewestWriteIsTheTrailingEdge() {
        val applied = CopyOnWriteArrayList<Int>()
        val firstWrite = CountDownLatch(1)
        val dispatcher = VolumeUpdateDispatcher(intervalMs = 5L) { volume ->
            applied.add(volume)
            firstWrite.countDown()
        }

        dispatcher.submit(1)
        assertTrue(firstWrite.await(1, TimeUnit.SECONDS), "the first volume write should start immediately")
        for (volume in 2..20) dispatcher.submit(volume)

        assertTrue(waitUntil { applied.lastOrNull() == 20 }, "the final slider position must reach libVLC")
        assertEquals(1, applied.first())
        assertEquals(20, applied.last())
    }

    @Test
    fun submissionsAreClampedToTheVolumeRange() {
        val applied = CopyOnWriteArrayList<Int>()
        val dispatcher = VolumeUpdateDispatcher(intervalMs = 1L) { applied.add(it) }
        dispatcher.submit(120)
        assertTrue(waitUntil { applied.lastOrNull() == 100 })
    }

    private fun waitUntil(timeoutMs: Long = 1000L, condition: () -> Boolean): Boolean {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (System.nanoTime() < deadline) {
            if (condition()) return true
            Thread.sleep(5L)
        }
        return condition()
    }
}
