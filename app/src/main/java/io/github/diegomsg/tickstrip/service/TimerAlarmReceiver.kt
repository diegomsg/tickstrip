package io.github.diegomsg.tickstrip.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Wakes the service when the [android.app.AlarmManager] deadline is reached, so timers ring
 * even while the device is in Doze and the ticker is frozen.
 */
class TimerAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_ALARM = "io.github.diegomsg.tickstrip.alarm.FIRED"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALARM) return
        TimerService.alarmFired(context)
    }
}
