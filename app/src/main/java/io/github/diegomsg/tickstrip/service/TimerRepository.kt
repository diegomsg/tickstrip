package io.github.diegomsg.tickstrip.service

import io.github.diegomsg.tickstrip.core.TimerRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The single source of truth of the app, deliberately kept in memory only.
 *
 * There is no Room database, no DataStore and no SharedPreferences: killing the process
 * wipes every timer, which is the documented behaviour of TickStrip.
 */
object TimerRepository {
    private val _timers = MutableStateFlow<List<TimerRecord>>(emptyList())
    val timers: StateFlow<List<TimerRecord>> = _timers.asStateFlow()

    internal fun publish(records: List<TimerRecord>) {
        _timers.value = records
    }
}

/**
 * Whether the app UI is on screen. While it is, an alarm rings inside the app (sound and
 * vibration driven by the service) instead of covering the row with a heads-up notification.
 */
object AppVisibility {
    @Volatile
    var inForeground: Boolean = false
}

/**
 * In-memory preference for the optional `SYSTEM_ALERT_WINDOW` boost. Off by default and,
 * like everything else, not persisted.
 */
object BringToFrontSetting {
    @Volatile
    var enabled: Boolean = false
}
