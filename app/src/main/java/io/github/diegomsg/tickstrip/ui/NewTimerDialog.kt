package io.github.diegomsg.tickstrip.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.diegomsg.tickstrip.R
import io.github.diegomsg.tickstrip.ui.theme.TimerDigitsSmallStyle
import kotlinx.coroutines.flow.distinctUntilChanged

private val WheelItemHeight = 38.dp
private const val WheelVisibleItems = 5
private const val WheelWrapItems = 2

/**
 * `HH:MM:SS` numeric selector. Every new timer starts empty (00:00:00) and only becomes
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
                Row(modifier = Modifier.fillMaxWidth()) {
                    WheelLabel(stringResource(R.string.label_hours), Modifier.weight(1f))
                    Spacer(Modifier.width(16.dp))
                    WheelLabel(stringResource(R.string.label_minutes), Modifier.weight(1f))
                    Spacer(Modifier.width(16.dp))
                    WheelLabel(stringResource(R.string.label_seconds), Modifier.weight(1f))
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    WheelColumn(
                        range = 0..23,
                        value = hours,
                        onValueChange = { hours = it },
                        modifier = Modifier.weight(1f),
                    )
                    WheelSeparator()
                    WheelColumn(
                        range = 0..59,
                        value = minutes,
                        onValueChange = { minutes = it },
                        modifier = Modifier.weight(1f),
                    )
                    WheelSeparator()
                    WheelColumn(
                        range = 0..59,
                        value = seconds,
                        onValueChange = { seconds = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(14.dp))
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
private fun WheelLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Composable
private fun WheelSeparator() {
    Text(
        text = ":",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 1.dp),
    )
}

/**
 * A snapping number wheel built on a [LazyColumn]. The value list is padded with two copies
 * of its edges on each side so the wheel always shows neighbours, and snapping is done
 * manually when the scroll stops, avoiding experimental snapping APIs.
 */
@Composable
private fun WheelColumn(
    range: IntRange,
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cycle = remember(range) { range.toList() }
    val wheelValues = remember(cycle) {
        cycle.takeLast(WheelWrapItems) + cycle + cycle.take(WheelWrapItems)
    }
    val offset = WheelWrapItems
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = (offset + value - range.first).coerceIn(0, wheelValues.lastIndex),
    )
    val itemHeightPx = with(LocalDensity.current) { WheelItemHeight.toPx() }
    val shape = RoundedCornerShape(14.dp)
    val dialogColor = MaterialTheme.colorScheme.surfaceContainerHigh

    fun centeredIndex(): Int {
        val extra = if (state.firstVisibleItemScrollOffset >= itemHeightPx / 2f) 1 else 0
        return (state.firstVisibleItemIndex + extra).coerceIn(0, wheelValues.lastIndex)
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

    LaunchedEffect(state, wheelValues) {
        snapshotFlow { wheelValues[centeredIndex()] }
            .distinctUntilChanged()
            .collect(onValueChange)
    }

    // Tapping a number (or a programmatic change) scrolls the wheel to it.
    LaunchedEffect(value) {
        if (state.isScrollInProgress) return@LaunchedEffect
        if (wheelValues[centeredIndex()] == value) return@LaunchedEffect
        state.animateScrollToItem((offset + value - range.first).coerceIn(0, wheelValues.lastIndex))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(WheelItemHeight * WheelVisibleItems)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape),
    ) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = WheelItemHeight * WheelWrapItems),
        ) {
            items(wheelValues) { number ->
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

        // Fade the edges so the wheel reads as a wheel.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(WheelItemHeight * WheelWrapItems)
                .background(Brush.verticalGradient(listOf(dialogColor, dialogColor.copy(alpha = 0f)))),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(WheelItemHeight * WheelWrapItems)
                .background(Brush.verticalGradient(listOf(dialogColor.copy(alpha = 0f), dialogColor))),
        )
    }
}
