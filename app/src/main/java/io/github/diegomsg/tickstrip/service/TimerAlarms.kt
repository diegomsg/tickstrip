package io.github.diegomsg.tickstrip.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.diegomsg.tickstrip.core.TimerRecord

/**
 * Exact-alarm plumbing. Timers use `setExactAndAllowWhileIdle` on the elapsed-realtime
 * timeline; if the user revoked the exact-alarm capability (Android 12+) the app degrades
 * to `setAndAllowWhileIdle` instead of crashing.
 */
object TimerAlarms {

    private const val REQUEST_CODE = 41

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, TimerAlarmReceiver::class.java).setAction(TimerAlarmReceiver.ACTION_ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return manager.canScheduleExactAlarms()
    }

    fun scheduleNext(context: Context, records: List<TimerRecord>) {
        val deadline = records.filter { it.isRunning }.minOfOrNull { it.deadlineMs }
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val operation = pendingIntent(context)
        manager.cancel(operation)
        if (deadline == null) return
        try {
            if (canScheduleExact(context)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, operation)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, operation)
            }
        } catch (_: SecurityException) {
            // Last-resort fallback; the service ticker still fires the alarm on its own.
            manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, operation)
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context))
    }
}
