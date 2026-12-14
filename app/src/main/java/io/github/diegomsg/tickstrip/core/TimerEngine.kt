package io.github.diegomsg.tickstrip.core

import android.os.SystemClock

/**
 * Pure, framework-free timer state machine.
 *
 * All the business rules of TickStrip live here so they can be unit tested without an
 * emulator:
 *  - every new timer is disposable and starts running;
 *  - a disposable timer is dropped when the user silences it;
 *  - a pinned timer is reset to its full duration and stays in the list;
 *  - any timer can be paused, resumed or removed at any time.
 */
class TimerEngine(private val clock: () -> Long = SystemClock::elapsedRealtime) {

    private val timers = LinkedHashMap<Long, TimerRecord>()
    private var nextId = 1L

    fun records(): List<TimerRecord> = timers.values.toList()

    fun record(id: Long): TimerRecord? = timers[id]

    fun create(durationMs: Long, pinned: Boolean = false): TimerRecord {
        require(durationMs > 0L) { "duration must be positive" }
        val now = clock()
        val record = TimerRecord(
            id = nextId++,
            durationMs = durationMs,
            remainingMs = durationMs,
            deadlineMs = now + durationMs,
            status = TimerStatus.RUNNING,
            pinned = pinned,
        )
        timers[record.id] = record
        return record
    }

    /**
     * Advances every running timer to [clock] time.
     *
     * @return the ids that started ringing during this tick, in list order.
     */
    fun tick(): List<Long> {
        val now = clock()
        val fired = ArrayList<Long>(0)
        val iterator = timers.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val record = entry.value
            if (record.status != TimerStatus.RUNNING) continue
            val remaining = record.deadlineMs - now
            if (remaining <= 0L) {
                entry.setValue(record.copy(remainingMs = 0L, status = TimerStatus.RINGING))
                fired += record.id
            } else if (remaining != record.remainingMs) {
                entry.setValue(record.copy(remainingMs = remaining))
            }
        }
        return fired
    }

    /** Pauses a running timer, freezing the remaining time. */
    fun pause(id: Long): Boolean {
        val record = timers[id] ?: return false
        if (record.status != TimerStatus.RUNNING) return false
        val remaining = (record.deadlineMs - clock()).coerceAtLeast(0L)
        timers[id] = record.copy(remainingMs = remaining, status = TimerStatus.PAUSED)
        return true
    }

    /** Resumes (or restarts, when a pinned timer was silenced) a paused timer. */
    fun resume(id: Long): Boolean {
        val record = timers[id] ?: return false
        if (record.status == TimerStatus.RUNNING) return false
        val remaining = if (record.remainingMs <= 0L) record.durationMs else record.remainingMs
        val now = clock()
        timers[id] = record.copy(
            remainingMs = remaining,
            deadlineMs = now + remaining,
            status = TimerStatus.RUNNING,
        )
        return true
    }

    /**
     * The user dismissed the alarm.
     *
     * Disposable timers leave the list; pinned timers stay, rewound to their full duration and
     * paused, ready for the next run.
     */
    fun silence(id: Long): Boolean {
        val record = timers[id] ?: return false
        if (record.status != TimerStatus.RINGING) return false
        if (record.pinned) {
            timers[id] = record.copy(
                remainingMs = record.durationMs,
                deadlineMs = 0L,
                status = TimerStatus.PAUSED,
            )
        } else {
            timers.remove(id)
        }
        return true
    }

    /** Manual removal. Returns the removed record so the UI can offer "Undo". */
    fun remove(id: Long): TimerRecord? = timers.remove(id)

    /** Undo of [remove]; the timer keeps its id, remaining time and state. */
    fun restore(record: TimerRecord) {
        timers[record.id] = record
        if (record.id >= nextId) nextId = record.id + 1
    }

    fun togglePinned(id: Long): Boolean? {
        val record = timers[id] ?: return null
        val pinned = !record.pinned
        timers[id] = record.copy(pinned = pinned)
        return pinned
    }

    fun setPinned(id: Long, pinned: Boolean): Boolean {
        val record = timers[id] ?: return false
        if (record.pinned == pinned) return false
        timers[id] = record.copy(pinned = pinned)
        return true
    }

    /** Earliest deadline among running timers, or null when nothing is scheduled. */
    fun nextDeadline(): Long? =
        timers.values.filter { it.status == TimerStatus.RUNNING }.minOfOrNull { it.deadlineMs }

    fun clear() {
        timers.clear()
    }
}
