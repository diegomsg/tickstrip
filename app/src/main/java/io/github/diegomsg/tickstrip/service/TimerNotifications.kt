package io.github.diegomsg.tickstrip.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.diegomsg.tickstrip.MainActivity
import io.github.diegomsg.tickstrip.R
import io.github.diegomsg.tickstrip.core.TimerRecord
import io.github.diegomsg.tickstrip.core.formatRemaining

/**
 * Native notification surface: three channels (service, ongoing timers, high-importance
 * alarms) and, per timer, the Pause/Resume and Silence actions.
 */
class TimerNotifications(private val context: Context) {

    companion object {
        const val CHANNEL_SERVICE = "tickstrip_service"
        const val CHANNEL_TIMERS = "tickstrip_timers"
        const val CHANNEL_ALARM = "tickstrip_alarm"

        const val SERVICE_NOTIFICATION_ID = 1
        private const val TIMER_ID_BASE = 1_000
        private const val ALARM_ID_BASE = 2_000

        fun createChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return

            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_SERVICE,
                    context.getString(R.string.channel_service_name),
                    NotificationManager.IMPORTANCE_MIN,
                ).apply {
                    description = context.getString(R.string.channel_service_desc)
                    setShowBadge(false)
                },
            )

            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_TIMERS,
                    context.getString(R.string.channel_timers_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.channel_timers_desc)
                    setShowBadge(false)
                },
            )

            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ALARM,
                    context.getString(R.string.channel_alarm_name),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.channel_alarm_desc)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0L, 350L, 250L, 350L)
                    enableLights(true)
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    setBypassDnd(true)
                },
            )
        }
    }

    private val manager = context.getSystemService(NotificationManager::class.java)
    private val lowPriorityIds = mutableSetOf<Int>()
    private val alarmIds = mutableSetOf<Int>()

    private fun allowed(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    private fun notifySafely(id: Int, notification: Notification) {
        if (!allowed()) return
        try {
            manager?.notify(id, notification)
        } catch (_: SecurityException) {
            // Notifications revoked at runtime: the in-app UI still shows the timer.
        }
    }

    fun contentIntent(): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun actionIntent(timerId: Long, action: String, requestSlot: Int): PendingIntent =
        PendingIntent.getService(
            context,
            (timerId * 10 + requestSlot).toInt(),
            TimerService.intent(context, action, timerId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** The persistent, silent notification that keeps the foreground service alive. */
    fun foreground(records: List<TimerRecord>): Notification {
        val running = records.count { it.isRunning }
        val ringing = records.count { it.isRinging }
        val text = when {
            records.isEmpty() -> context.getString(R.string.notification_service_empty)
            ringing > 0 -> context.resources.getQuantityString(
                R.plurals.notification_ringing_timers,
                ringing,
                ringing,
            )

            running > 0 -> context.resources.getQuantityString(
                R.plurals.notification_active_timers,
                running,
                running,
            )

            else -> context.resources.getQuantityString(
                R.plurals.notification_paused_timers,
                records.size,
                records.size,
            )
        }
        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(contentIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    /** Silent, permission-checked refresh of the foreground-service notification. */
    fun updateForeground(records: List<TimerRecord>) {
        notifySafely(SERVICE_NOTIFICATION_ID, foreground(records))
    }

    /** Adds, updates and forgets the per-timer notifications. */
    fun sync(records: List<TimerRecord>, appVisible: Boolean) {
        val alive = records.map { it.id }.toSet()
        (lowPriorityIds + alarmIds).forEach { id ->
            val timerId = when {
                id >= ALARM_ID_BASE -> (id - ALARM_ID_BASE).toLong()
                else -> (id - TIMER_ID_BASE).toLong()
            }
            if (timerId !in alive) manager?.cancel(id)
        }
        lowPriorityIds.retainAll { (it - TIMER_ID_BASE).toLong() in alive }
        alarmIds.retainAll { (it - ALARM_ID_BASE).toLong() in alive }

        records.forEach { record ->
            val lowId = TIMER_ID_BASE + record.id.toInt()
            val alarmId = ALARM_ID_BASE + record.id.toInt()
            if (record.isRinging) {
                if (appVisible) {
                    // Ringing while the user is looking at the list: keep it in the silent
                    // channel so the heads-up does not cover the row. The service plays sound.
                    if (alarmId in alarmIds) {
                        manager?.cancel(alarmId)
                        alarmIds -= alarmId
                    }
                    notifySafely(lowId, ringingNotification(record))
                    lowPriorityIds += lowId
                } else {
                    if (lowId in lowPriorityIds) {
                        manager?.cancel(lowId)
                        lowPriorityIds -= lowId
                    }
                    notifySafely(alarmId, alarmNotification(record))
                    alarmIds += alarmId
                }
            } else {
                if (alarmId in alarmIds) {
                    manager?.cancel(alarmId)
                    alarmIds -= alarmId
                }
                notifySafely(lowId, timerNotification(record))
                lowPriorityIds += lowId
            }
        }
    }

    private fun timerNotification(record: TimerRecord): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_TIMERS)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(formatRemaining(record.remainingMs))
            .setContentText(
                context.getString(
                    if (record.pinned) R.string.timer_pinned else R.string.timer_disposable,
                ),
            )
            .setContentIntent(contentIntent())
            .setOngoing(record.isRunning)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(1_000, (record.progress * 1_000).toInt(), false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (record.isRunning) {
            builder.addAction(
                R.drawable.ic_stat_pause,
                context.getString(R.string.action_pause),
                actionIntent(record.id, TimerService.ACTION_PAUSE, 1),
            )
        } else {
            builder.addAction(
                R.drawable.ic_stat_play,
                context.getString(R.string.action_resume),
                actionIntent(record.id, TimerService.ACTION_RESUME, 2),
            )
        }
        builder.addAction(
            R.drawable.ic_stat_silence,
            context.getString(R.string.action_remove),
            actionIntent(record.id, TimerService.ACTION_REMOVE, 3),
        )
        return builder.build()
    }

    private fun ringingNotification(record: TimerRecord): Notification =
        NotificationCompat.Builder(context, CHANNEL_TIMERS)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(context.getString(R.string.notification_finished_title))
            .setContentText(
                context.getString(
                    R.string.notification_finished_body,
                    formatRemaining(record.durationMs),
                ),
            )
            .setContentIntent(contentIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                R.drawable.ic_stat_silence,
                context.getString(R.string.action_silence),
                actionIntent(record.id, TimerService.ACTION_SILENCE, 4),
            )
            .addAction(
                R.drawable.ic_stat_pin,
                context.getString(
                    if (record.pinned) R.string.action_unpin else R.string.action_pin,
                ),
                actionIntent(record.id, TimerService.ACTION_TOGGLE_PIN, 5),
            )
            .build()

    private fun alarmNotification(record: TimerRecord): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(context.getString(R.string.notification_finished_title))
            .setContentText(
                context.getString(
                    R.string.notification_finished_body,
                    formatRemaining(record.durationMs),
                ),
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setContentIntent(contentIntent())
            .setFullScreenIntent(contentIntent(), true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .addAction(
                R.drawable.ic_stat_silence,
                context.getString(R.string.action_silence),
                actionIntent(record.id, TimerService.ACTION_SILENCE, 4),
            )
            .addAction(
                R.drawable.ic_stat_pin,
                context.getString(
                    if (record.pinned) R.string.action_unpin else R.string.action_pin,
                ),
                actionIntent(record.id, TimerService.ACTION_TOGGLE_PIN, 5),
            )
        return builder.build()
    }

    fun cancelAlarm(timerId: Long) {
        val id = ALARM_ID_BASE + timerId.toInt()
        manager?.cancel(id)
        alarmIds -= id
    }

    fun cancelAll() {
        (lowPriorityIds + alarmIds).forEach { manager?.cancel(it) }
        lowPriorityIds.clear()
        alarmIds.clear()
    }
}
