package io.github.diegomsg.tickstrip.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.diegomsg.tickstrip.R
import io.github.diegomsg.tickstrip.ui.theme.TimerDigitsSmallStyle
import kotlinx.coroutines.flow.distinctUntilChanged

private val WheelItemHeight = 38.dp
private const val WheelVisibleItems = 5

/**
 * `HH:MM:SS` numeric selector: every new timer starts empty (00:00:00) and only becomes
 * creatable once a positive duration is chosen.
 */
@Composable
fun NewTimerDialog(
    onDismiss: () -> Unit,
    onStart: (Long) -> Unit,
) {
    var hours by rememberSaveable { mutableIntStateOf(0) }
    var minutes by rememberSaveable { mutableIntStateOf(0) }
    var seconds by rememberSaveable { mutableIntStateOf(0) }
    val totalMs = hours * 3_600_000L + minutes * 60_000L + seconds * 1_000L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_timer_title)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WheelColumn(
                        range = 0..23,
                        value = hours,
                        onValueChange = { hours = it },
                        label = stringResource(R.string.label_hours),
                        modifier = Modifier.weight(1f),
                    )
                    Separator()
                    WheelColumn(
                        range = 0..59,
                        value = minutes,
                        onValueChange = { minutes = it },
                        label = stringResource(R.string.label_minutes),
                        modifier = Modifier.weight(1f),
                    )
                    Separator()
                    WheelColumn(
                        range = 0..59,
                        value = seconds,
                        onValueChange = { seconds = it },
                        label = stringResource(R.string.label_seconds),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "%02d:%02d:%02d".format(hours, minutes, seconds),
                    style = TimerDigitsSmallStyle,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onStart(totalMs) },
                enabled = totalMs > 0L,
            ) {
                Text(stringResource(R.string.action_start))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun Separator() {
    Text(
        text = ":",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 14.dp),
    )
}

/**
 * A snapping number wheel built on a [LazyColumn]. Snapping is done manually on scroll end
 * so the component does not depend on experimental snapping APIs.
 */
@Composable
private fun WheelColumn(
    range: IntRange,
    value: Int,
    onValueChange: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = (value - range.first).coerceAtLeast(0),
    )
    val itemHeightPx = with(LocalDensity.current) { WheelItemHeight.toPx() }
    val values = remember(range) { range.toList() }
    val shape = RoundedCornerShape(14.dp)

    fun centeredIndex(): Int {
        val extra = if (state.firstVisibleItemScrollOffset >= itemHeightPx / 2f) 1 else 0
        return (state.firstVisibleItemIndex + extra).coerceIn(0, values.lastIndex)
    }

    // Snap to the nearest row once the finger/fling stops.
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .collect { scrolling ->
                if (!scrolling) {
                    val target = centeredIndex()
                    if (state.firstVisibleItemIndex != target ||
                        state.firstVisibleItemScrollOffset != 0
                    ) {
                        state.animateScrollToItem(target)
                    }
                }
            }
    }

    LaunchedEffect(state, values) {
        snapshotFlow { centeredIndex() }
            .distinctUntilChanged()
            .collect { index -> onValueChange(values[index]) }
    }

    // Tapping a number (or a programmatic change) scrolls the wheel to it.
    LaunchedEffect(value) {
        if (state.isScrollInProgress) return@LaunchedEffect
        val target = (value - range.first).coerceIn(0, values.lastIndex)
        if (centeredIndex() != target) state.animateScrollToItem(target)
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(WheelItemHeight * WheelVisibleItems)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f)),
        ) {
            LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = WheelItemHeight * 2),
            ) {
                items(values) { number ->
                    val selected = number == value
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(WheelItemHeight)
                            .clickable { onValueChange(number) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = number.toString().padStart(2, '0'),
                            style = TimerDigitsSmallStyle,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            },
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }

            // Centre band: the row that will actually be picked.
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(WheelItemHeight),
            ) {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.TopCenter),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                )
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                )
            }

            // Fade edges so the wheel reads as a wheel.
            val dialogColor = MaterialTheme.colorScheme.surfaceContainerHigh
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(WheelItemHeight * 2)
                    .background(
                        Brush.verticalGradient(
                            listOf(dialogColor, dialogColor.copy(alpha = 0f)),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(WheelItemHeight * 2)
                    .background(
                        Brush.verticalGradient(
                            listOf(dialogColor.copy(alpha = 0f), dialogColor),
                        ),
                    ),
            )
        }
    }
}
