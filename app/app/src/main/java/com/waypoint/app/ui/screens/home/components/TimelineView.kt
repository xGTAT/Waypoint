package com.waypoint.app.ui.screens.home.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.waypoint.app.data.model.CalendarEventDto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Rotating palette for event chips.
 * Each event gets a color based on its index in the list.
 */
val EventColors = listOf(
    Color(0xFF53D7F1), // Teal
    Color(0xFFFFB95B), // Amber
    Color(0xFFCFBCFF), // Lavender
    Color(0xFFFF8A80), // Coral
    Color(0xFF80CBC4), // Mint
    Color(0xFFFFCC80), // Peach
)

private val hourFormatter = DateTimeFormatter.ofPattern("h a")

/** Height of one hour slot in dp. */
private val HOUR_HEIGHT: Dp = 72.dp

/** The range of hours to display. */
private const val START_HOUR = 6
private const val END_HOUR = 24

/**
 * Google Calendar–inspired vertical timeline for a single day.
 *
 * Renders hourly labels on the left, a thin vertical guide line,
 * and positions event chips at their correct time slots.
 */
@Composable
fun TimelineView(
    events: List<CalendarEventDto>,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val hourHeightPx = with(density) { HOUR_HEIGHT.toPx() }
    val totalHours = END_HOUR - START_HOUR
    val totalHeight = HOUR_HEIGHT * totalHours

    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    val nowIndicatorColor = MaterialTheme.colorScheme.error

    // Current time for the "now" indicator
    val currentTime = LocalTime.now()
    val currentMinuteOffset = (currentTime.hour - START_HOUR) * 60 + currentTime.minute
    val totalMinutes = totalHours * 60
    val nowFraction = currentMinuteOffset.toFloat() / totalMinutes

    // Stagger animation for event chips
    val chipAnimations = remember(events.size) {
        events.map { Animatable(0f) }
    }
    LaunchedEffect(events) {
        events.indices.forEach { i ->
            launch {
                delay(i * 80L)
                chipAnimations[i].animateTo(1f, animationSpec = tween(400))
            }
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        // ── Hour labels + horizontal dividers ──
        Column {
            for (hour in START_HOUR until END_HOUR) {
                Box(modifier = Modifier.height(HOUR_HEIGHT)) {
                    // Hour label
                    val label = LocalTime.of(hour % 24, 0).format(hourFormatter)
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .width(48.dp)
                            .padding(end = 8.dp, top = 0.dp),
                    )
                }
            }
        }

        // ── Vertical guide line ──
        Canvas(
            modifier = Modifier
                .padding(start = 48.dp)
                .width(1.dp)
                .height(totalHeight),
        ) {
            drawLine(
                color = dividerColor,
                start = Offset(0f, 0f),
                end = Offset(0f, size.height),
                strokeWidth = 1f,
            )
        }

        // ── Horizontal dividers at each hour ──
        Canvas(
            modifier = Modifier
                .padding(start = 48.dp)
                .fillMaxWidth()
                .height(totalHeight),
        ) {
            for (i in 0..totalHours) {
                val y = i * hourHeightPx
                drawLine(
                    color = dividerColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f,
                )
            }
        }

        // ── Current time indicator (red line + dot) ──
        if (nowFraction in 0f..1f) {
            val nowY = totalHeight * nowFraction
            Canvas(
                modifier = Modifier
                    .padding(start = 40.dp)
                    .fillMaxWidth()
                    .height(totalHeight),
            ) {
                val yPx = nowFraction * size.height
                // Dot
                drawCircle(
                    color = nowIndicatorColor,
                    radius = 6f,
                    center = Offset(8.dp.toPx(), yPx),
                )
                // Line
                drawLine(
                    color = nowIndicatorColor,
                    start = Offset(8.dp.toPx(), yPx),
                    end = Offset(size.width, yPx),
                    strokeWidth = 2.5f,
                )
            }
        }

        // ── Event chips positioned on the timeline ──
        events.forEachIndexed { index, event ->
            val (startMin, endMin) = parseEventMinuteRange(event)
            if (startMin == null || endMin == null) return@forEachIndexed

            val startOffset = startMin - (START_HOUR * 60)
            val duration = (endMin - startMin).coerceAtLeast(30) // min 30 min visual height
            val topDp = HOUR_HEIGHT * startOffset / 60f
            val chipHeight = HOUR_HEIGHT * duration / 60f

            val chipColor = EventColors[index % EventColors.size]
            val animProgress = if (index < chipAnimations.size) chipAnimations[index].value else 1f

            TimelineEventChip(
                event = event,
                accentColor = chipColor,
                modifier = Modifier
                    .padding(start = 56.dp, end = 16.dp)
                    .offset { IntOffset(0, with(density) { topDp.roundToPx() }) }
                    .height(chipHeight)
                    .fillMaxWidth()
                    .alpha(animProgress)
                    .offset { IntOffset(((1f - animProgress) * 40).toInt(), 0) },
            )
        }
    }
}

/**
 * Parses the start and end times of an event into minute-of-day values
 * in the device's local timezone.
 */
private fun parseEventMinuteRange(event: CalendarEventDto): Pair<Int?, Int?> {
    return try {
        val startLocal = OffsetDateTime.parse(event.startTime)
            .atZoneSameInstant(ZoneId.systemDefault())
            .toLocalTime()
        val endLocal = OffsetDateTime.parse(event.endTime)
            .atZoneSameInstant(ZoneId.systemDefault())
            .toLocalTime()
        Pair(startLocal.hour * 60 + startLocal.minute, endLocal.hour * 60 + endLocal.minute)
    } catch (_: Exception) {
        Pair(null, null)
    }
}
