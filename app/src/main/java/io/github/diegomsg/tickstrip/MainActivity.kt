package io.github.diegomsg.tickstrip

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.diegomsg.tickstrip.service.AppVisibility
import io.github.diegomsg.tickstrip.service.TimerService
import io.github.diegomsg.tickstrip.ui.TickStripApp
import io.github.diegomsg.tickstrip.ui.theme.TickStripTheme

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_FOCUS_TIMER = "io.github.diegomsg.tickstrip.extra.FOCUS_TIMER"
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.inForeground = true
        TimerService.refresh(this)
    }

    override fun onStop() {
        AppVisibility.inForeground = false
        TimerService.refresh(this)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        setContent {
            TickStripTheme {
                TickStripApp()
            }
        }
    }
}
