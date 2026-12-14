package io.github.diegomsg.tickstrip.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Only the behaviour that defines the product is covered: idle -> ringing, the disposable
 * vs pinned difference on silence, pause/resume arithmetic, manual removal with undo, and
 * the "ring exactly once" contract of the ticker.
 */
class TimerEngineTest {

    private var now = 1_000L
    private val engine = TimerEngine { now }

    @Test
    fun `disposable timer rings then leaves the list when silenced`() {
        val timer = engine.create(durationMs = 5_000L)
        assertFalse(timer.pinned)
        assertEquals(TimerStatus.RUNNING, timer.status)

        now += 4_999L
        assertTrue(engine.tick().isEmpty())
        assertEquals(1, engine.records().size)

        now += 1L
        assertEquals(listOf(timer.id), engine.tick())
        assertEquals(TimerStatus.RINGING, engine.record(timer.id)?.status)

        assertTrue(engine.silence(timer.id))
        assertTrue(engine.records().isEmpty())
    }

    @Test
    fun `pinned timer stays after silence with a full duration and can ring again`() {
        val timer = engine.create(durationMs = 2_000L)
        assertNotNull(engine.togglePinned(timer.id))
        assertTrue(engine.record(timer.id)!!.pinned)

        now += 2_000L
        assertEquals(listOf(timer.id), engine.tick())
        assertTrue(engine.silence(timer.id))

        val reset = engine.record(timer.id)
        assertNotNull(reset)
        assertEquals(TimerStatus.PAUSED, reset!!.status)
        assertEquals(2_000L, reset.remainingMs)

        assertTrue(engine.resume(timer.id))
        now += 1_999L
        assertTrue(engine.tick().isEmpty())
        now += 1L
        assertEquals(listOf(timer.id), engine.tick())
    }

    @Test
    fun `pause freezes the remaining time and resume restarts from it`() {
        val timer = engine.create(durationMs = 10_000L)
        now += 3_250L
        engine.tick()
        assertEquals(6_750L, engine.record(timer.id)!!.remainingMs)
        assertTrue(engine.pause(timer.id))

        now += 60_000L
        engine.tick()
        val paused = engine.record(timer.id)!!
        assertEquals(TimerStatus.PAUSED, paused.status)
        assertEquals(6_750L, paused.remainingMs)

        assertTrue(engine.resume(timer.id))
        now += 6_749L
        assertTrue(engine.tick().isEmpty())
        now += 1L
        assertEquals(listOf(timer.id), engine.tick())
    }

    @Test
    fun `removal returns the record so undo can restore id state and remaining time`() {
        val timer = engine.create(durationMs = 9_000L)
        now += 4_000L
        engine.tick()

        val removed = engine.remove(timer.id)
        assertNotNull(removed)
        assertNull(engine.record(timer.id))

        engine.restore(removed!!)
        val restored = engine.record(timer.id)
        assertNotNull(restored)
        assertEquals(TimerStatus.RUNNING, restored!!.status)
        assertEquals(5_000L, restored.remainingMs)
    }

    @Test
    fun `ids are never reused after an undo`() {
        val first = engine.create(1_000L)
        val removed = engine.remove(first.id)!!
        engine.restore(removed)
        val second = engine.create(1_000L)
        assertTrue(second.id > first.id)
    }

    @Test
    fun `a ringing timer is reported once and silence ignores non ringing timers`() {
        val timer = engine.create(1_000L)
        now += 1_000L
        assertEquals(listOf(timer.id), engine.tick())
        assertTrue(engine.tick().isEmpty())
        assertFalse(engine.silence(-1L))
    }

    @Test
    fun `next deadline tracks only running timers`() {
        val first = engine.create(3_000L)
        val second = engine.create(8_000L)
        assertEquals(first.deadlineMs, engine.nextDeadline())

        engine.pause(first.id)
        assertEquals(second.deadlineMs, engine.nextDeadline())

        engine.pause(second.id)
        assertNull(engine.nextDeadline())
    }

    @Test
    fun `remaining time is rounded up for display`() {
        assertEquals("00:05", formatRemaining(4_001L))
        assertEquals("00:04", formatRemaining(4_000L))
        assertEquals("1:00:00", formatRemaining(3_600_000L))
        assertEquals("00:00", formatRemaining(0L))
    }
}
