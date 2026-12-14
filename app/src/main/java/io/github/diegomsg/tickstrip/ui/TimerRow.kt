package io.github.diegomsg.tickstrip.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import io.github.diegomsg.tickstrip.R
import io.github.diegomsg.tickstrip.core.TimerDefaults
import io.github.diegomsg.tickstrip.core.TimerRecord
import io.github.diegomsg.tickstrip.core.formatRemaining
import io.github.diegomsg.tickstrip.ui.theme.TimerDigitsStyle
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * One timer row: neon pause/resume button, tabular countdown, progress bar, fixed-direction
 * swipe gestures and a 3 s hold to toggle the pinned flag.
 *
 * The gesture container forces [LayoutDirection.Ltr] so "drag right = pause/resume" and
 * "drag left = delete" keep their *physical* direction in RTL locales.
 */
@Composable
fun TimerRow(
    timer: TimerRecord,
    onPrimaryAction: () -> Unit,
    onDelete: () -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    val translation = remember(timer.id) { Animatable(0f) }
    var holdProgress by remember(timer.id) { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val thresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
    val maxDragPx = with(LocalDensity.current) { 168.dp.toPx() }
    val offset = translation.value
    val accent = when {
        timer.isRinging -> scheme.error
        timer.pinned -> scheme.secondary
        else -> scheme.primary
    }

    val pinDescription = stringResource(
        if (timer.pinned) R.string.action_unpin else R.string.action_pin,
    )
    val actionDescription = stringResource(
        when {
            timer.isRinging -> R.string.action_silence
            timer.isRunning -> R.string.action_pause
            else -> R.string.action_resume
        },
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(scheme.surfaceContainerHigh),
        ) {
            // Action reveal layer (left: pause/resume, right: delete).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(92.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (timer.isRinging) {
                        Icons.Rounded.NotificationsOff
                    } else if (timer.isRunning) {
                        Icons.Rounded.Pause
                    } else {
                        Icons.Rounded.PlayArrow
                    },
                    contentDescription = null,
                    tint = scheme.primary.copy(alpha = (offset / thresholdPx).coerceIn(0f, 1f)),
                    modifier = Modifier.size(28.dp),
                )
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = scheme.error.copy(alpha = (-offset / thresholdPx).coerceIn(0f, 1f)),
                    modifier = Modifier.size(28.dp),
                )
            }

            Surface(
                shape = shape,
                color = scheme.surfaceContainer,
                tonalElevation = 2.dp,
                border = when {
                    timer.isRinging -> BorderStroke(1.dp, scheme.error.copy(alpha = 0.55f))
                    timer.pinned -> BorderStroke(1.dp, scheme.secondary.copy(alpha = 0.45f))
                    else -> BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = translation.value }
                    .drawBehind {
                        if (holdProgress > 0f) {
                            drawRect(
                                color = scheme.primary.copy(alpha = 0.85f),
                                size = Size(size.width * holdProgress, 3.dp.toPx()),
                            )
                        }
                    }
                    .pointerInput(timer.id, timer.status, timer.pinned) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downTime = down.uptimeMillis
                            var dragging = false
                            var longPressed = false
                            var deltaX = 0f
                            holdProgress = 0f
                            while (true) {
                                val event = withTimeoutOrNull(16L) { awaitPointerEvent() }
                                val change = event?.changes?.firstOrNull { it.id == down.id }
                                val elapsed = SystemClock.uptimeMillis() - downTime

                                if (change != null) {
                                    deltaX = change.position.x - down.position.x
                                    val deltaY = change.position.y - down.position.y
                                    // Vertical movement belongs to the LazyColumn, not to us.
                                    if (!dragging &&
                                        abs(deltaY) > viewConfiguration.touchSlop &&
                                        abs(deltaY) > abs(deltaX)
                                    ) {
                                        holdProgress = 0f
                                        scope.launch { translation.animateTo(0f) }
                                        return@awaitEachGesture
                                    }
                                    if (!dragging && abs(deltaX) > viewConfiguration.touchSlop) {
                                        dragging = true
                                        holdProgress = 0f
                                    }
                                    if (dragging) change.consume()
                                }

                                if (!dragging) {
                                    holdProgress =
                                        (elapsed.toFloat() / TimerDefaults.LONG_PRESS_MS)
                                            .coerceIn(0f, 1f)
                                    if (elapsed >= TimerDefaults.LONG_PRESS_MS) {
                                        longPressed = true
                                        holdProgress = 0f
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onTogglePin()
                                        break
                                    }
                                } else {
                                    scope.launch {
                                        translation.snapTo(
                                            deltaX.coerceIn(-maxDragPx, maxDragPx),
                                        )
                                    }
                                }

                                // Only a real pointer-up ends the gesture; a 16 ms
                                // timeout just means "still holding still".
                                if (event != null && change == null) break
                                if (change != null && !change.pressed) break
                            }
                            holdProgress = 0f
                            when {
                                longPressed -> scope.launch { translation.animateTo(0f) }
                                dragging && deltaX > thresholdPx -> {
                                    onPrimaryAction()
                                    scope.launch { translation.animateTo(0f) }
                                }

                                dragging && deltaX < -thresholdPx -> {
                                    scope.launch { translation.snapTo(0f) }
                                    onDelete()
                                }

                                else -> scope.launch { translation.animateTo(0f) }
                            }
                        }
                    },
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (timer.pinned) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = pinDescription,
                                        tint = scheme.secondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(
                                    text = formatRemaining(timer.remainingMs),
                                    style = TimerDigitsStyle,
                                    color = when {
                                        timer.isRinging -> scheme.error
                                        timer.pinned -> scheme.secondary
                                        else -> scheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(
                                        when {
                                            timer.isRinging -> R.string.state_ringing
                                            timer.isPaused -> R.string.state_paused
                                            else -> R.string.state_running
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(10.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = formatRemaining(timer.durationMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSurfaceVariant.copy(alpha = 0.75f),
                                )
                            }
                        }

                        NeonActionButton(
                            ringing = timer.isRinging,
                            running = timer.isRunning,
                            description = actionDescription,
                            accent = accent,
                            onClick = onPrimaryAction,
                        )
                    }

                    LinearProgressIndicator(
                        progress = { timer.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp),
                        color = accent,
                        trackColor = scheme.surfaceContainerHighest,
                    )
                }
            }
        }
    }
}

@Composable
private fun NeonActionButton(
    ringing: Boolean,
    running: Boolean,
    description: String,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(54.dp)
            .shadow(
                elevation = 14.dp,
                shape = CircleShape,
                ambientColor = accent.copy(alpha = 0.45f),
                spotColor = accent.copy(alpha = 0.85f),
            )
            .clip(CircleShape)
            .background(scheme.surface)
            .border(1.2.dp, accent.copy(alpha = 0.7f), CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = when {
                ringing -> Icons.Rounded.NotificationsOff
                running -> Icons.Rounded.Pause
                else -> Icons.Rounded.PlayArrow
            },
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(28.dp),
        )
    }
}
