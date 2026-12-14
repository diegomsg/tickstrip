package io.github.diegomsg.tickstrip.core

import kotlin.math.ceil

/** Lifecycle of a single in-memory timer. */
enum class TimerStatus {
    RUNNING,
    PAUSED,
    RINGING,
}

/**
 * A timer is never persisted: this record only ever lives inside the
 * [io.github.diegomsg.tickstrip.service.TimerRepository] singleton owned by the foreground service.
 *
 * [deadlineMs] is expressed on the [android.os.SystemClock.elapsedRealtime] timeline, never
 * wall-clock time, so changing the system time cannot fire or delay a timer.
 */
data class TimerRecord(
    val id: Long,
    val durationMs: Long,
    val remainingMs: Long,
    val deadlineMs: Long,
    val status: TimerStatus,
    val pinned: Boolean,
) {
    val isRunning: Boolean get() = status == TimerStatus.RUNNING
    val isRinging: Boolean get() = status == TimerStatus.RINGING
    val isPaused: Boolean get() = status == TimerStatus.PAUSED

    /** 0f at creation, 1f when the timer fires. */
    val progress: Float
        get() = if (durationMs <= 0L) 0f
        else (1f - remainingMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    /** Rounded up so a "1 second" timer is shown as 00:01 for one full second. */
    val remainingSeconds: Long get() = ceil(remainingMs / 1000.0).toLong().coerceAtLeast(0L)
}

/** `MM:SS` for timers under an hour, `H:MM:SS` above. */
fun formatRemaining(remainingMs: Long): String {
    val total = ceil(remainingMs / 1000.0).toLong().coerceAtLeast(0L)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    val mm = minutes.toString().padStart(2, '0')
    val ss = seconds.toString().padStart(2, '0')
    return if (hours > 0) "$hours:$mm:$ss" else "$mm:$ss"
}

object TimerDefaults {
    const val LONG_PRESS_MS = 3_000L
    const val TICK_MS = 200L
    const val MAX_DURATION_MS = 99L * 3600_000L
}
