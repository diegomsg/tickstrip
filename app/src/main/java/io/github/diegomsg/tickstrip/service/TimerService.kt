package io.github.diegomsg.tickstrip.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.content.ContextCompat
import io.github.diegomsg.tickstrip.MainActivity
import io.github.diegomsg.tickstrip.core.TimerDefaults
import io.github.diegomsg.tickstrip.core.TimerEngine
import io.github.diegomsg.tickstrip.core.TimerRecord
import io.github.diegomsg.tickstrip.core.TimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that owns the [TimerEngine] and therefore every timer in the app.
 *
 * The service is started on demand, keeps a silent notification while at least one timer
 * exists, updates the shared [TimerRepository] every [TimerDefaults.TICK_MS] and schedules
 * an exact alarm for the next deadline so timers still fire while the device dozes.
 */
class TimerService : Service() {

    companion object {
        const val ACTION_ADD = "io.github.diegomsg.tickstrip.action.ADD"
        const val ACTION_PAUSE = "io.github.diegomsg.tickstrip.action.PAUSE"
        const val ACTION_RESUME = "io.github.diegomsg.tickstrip.action.RESUME"
        const val ACTION_SILENCE = "io.github.diegomsg.tickstrip.action.SILENCE"
        const val ACTION_REMOVE = "io.github.diegomsg.tickstrip.action.REMOVE"
        const val ACTION_TOGGLE_PIN = "io.github.diegomsg.tickstrip.action.TOGGLE_PIN"
        const val ACTION_RESTORE = "io.github.diegomsg.tickstrip.action.RESTORE"
        const val ACTION_ALARM = "io.github.diegomsg.tickstrip.action.ALARM"

        const val EXTRA_TIMER_ID = "io.github.diegomsg.tickstrip.extra.TIMER_ID"
        const val EXTRA_DURATION_MS = "io.github.diegomsg.tickstrip.extra.DURATION_MS"
        const val EXTRA_PINNED = "io.github.diegomsg.tickstrip.extra.PINNED"
        const val EXTRA_REMAINING_MS = "io.github.diegomsg.tickstrip.extra.REMAINING_MS"
        const val EXTRA_DEADLINE_MS = "io.github.diegomsg.tickstrip.extra.DEADLINE_MS"
        const val EXTRA_STATUS = "io.github.diegomsg.tickstrip.extra.STATUS"

        fun intent(
            context: Context,
            action: String,
            timerId: Long = -1L,
        ): Intent = Intent(context, TimerService::class.java)
            .setAction(action)
            .putExtra(EXTRA_TIMER_ID, timerId)

        /** Fire-and-forget command dispatch; never crashes when the OS refuses the start. */
        fun send(context: Context, intent: Intent) {
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Background start restrictions: nothing can be done, state stays in memory.
            }
        }

        fun add(context: Context, durationMs: Long) {
            send(context, intent(context, ACTION_ADD).putExtra(EXTRA_DURATION_MS, durationMs))
        }

        fun alarmFired(context: Context) {
            send(context, intent(context, ACTION_ALARM))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val engine = TimerEngine()
    private lateinit var notifications: TimerNotifications
    private var tickerJob: Job? = null
    private var lastNotificationKey: String? = null

    override fun onCreate() {
        super.onCreate()
        notifications = TimerNotifications(this)
        TimerNotifications.createChannels(this)
        startForeground(
            TimerNotifications.SERVICE_NOTIFICATION_ID,
            notifications.foreground(emptyList()),
        )
        tickerJob = scope.launch { tick() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.let { handle(it) }
        publish(force = true)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        tickerJob?.cancel()
        scope.cancel()
        TimerAlarms.cancel(this)
        notifications.cancelAll()
        TimerRepository.publish(emptyList())
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Timers are intentionally in-memory only: removing the task ends them.
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun handle(intent: Intent) {
        val id = intent.getLongExtra(EXTRA_TIMER_ID, -1L)
        when (intent.action) {
            ACTION_ADD -> engine.create(
                durationMs = intent.getLongExtra(EXTRA_DURATION_MS, 0L).coerceIn(1_000L, TimerDefaults.MAX_DURATION_MS),
                pinned = intent.getBooleanExtra(EXTRA_PINNED, false),
            )

            ACTION_PAUSE -> engine.pause(id)
            ACTION_RESUME -> engine.resume(id)
            ACTION_SILENCE -> {
                engine.silence(id)
                notifications.cancelAlarm(id)
            }

            ACTION_REMOVE -> engine.remove(id)
            ACTION_TOGGLE_PIN -> engine.togglePinned(id)
            ACTION_RESTORE -> restore(intent)
            ACTION_ALARM -> engine.tick()
        }
    }

    private fun restore(intent: Intent) {
        val id = intent.getLongExtra(EXTRA_TIMER_ID, -1L)
        val duration = intent.getLongExtra(EXTRA_DURATION_MS, 0L)
        if (id <= 0L || duration <= 0L) return
        val status = TimerStatus.entries.firstOrNull {
            it.name == intent.getStringExtra(EXTRA_STATUS)
        } ?: TimerStatus.PAUSED
        engine.restore(
            TimerRecord(
                id = id,
                durationMs = duration,
                remainingMs = intent.getLongExtra(EXTRA_REMAINING_MS, duration),
                deadlineMs = intent.getLongExtra(EXTRA_DEADLINE_MS, 0L),
                status = status,
                pinned = intent.getBooleanExtra(EXTRA_PINNED, false),
            ),
        )
    }

    private suspend fun tick() {
        while (scope.isActive) {
            delay(TimerDefaults.TICK_MS)
            val fired = engine.tick()
            fired.forEach { id -> engine.record(id)?.let(::bringToFrontIfRequested) }
            if (engine.records().isEmpty()) {
                publish(force = true)
                break
            }
            publish()
        }
    }

    /** Single exit point: publishes state, refreshes notifications and reschedules alarms. */
    private fun publish(force: Boolean = false) {
        val records = engine.records()
        TimerRepository.publish(records)

        val key = records.joinToString("|") {
            "${it.id}:${it.status}:${it.remainingSeconds}:${it.pinned}"
        }
        if (force || key != lastNotificationKey) {
            lastNotificationKey = key
            notifications.sync(records)
            notifications.updateForeground(records)
        }

        if (records.isEmpty()) {
            TimerAlarms.cancel(this)
            notifications.cancelAll()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        TimerAlarms.scheduleNext(this, records)
    }

    private fun bringToFrontIfRequested(record: TimerRecord) {
        if (!BringToFrontSetting.enabled) return
        if (!Settings.canDrawOverlays(this)) return
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(MainActivity.EXTRA_FOCUS_TIMER, record.id),
            )
        } catch (_: Exception) {
            // The full-screen intent of the alarm notification is the fallback.
        }
    }
}
