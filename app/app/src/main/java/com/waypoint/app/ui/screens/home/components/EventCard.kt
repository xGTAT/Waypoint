package com.waypoint.app.ui.screens.home.components

import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin as LuMapPin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.waypoint.app.data.model.CalendarEventDto
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

/**
 * Parses an ISO-8601 timestamp string and converts it to the
 * device's local timezone for display.
 */
fun parseToLocalTime(isoString: String): String {
    return try {
        val odt = OffsetDateTime.parse(isoString)
        odt.atZoneSameInstant(ZoneId.systemDefault()).format(timeFormatter)
    } catch (_: Exception) {
        try {
            val instant = Instant.parse(isoString)
            instant.atZone(ZoneId.systemDefault()).format(timeFormatter)
        } catch (_: Exception) {
            try {
                val instant = Instant.parse("${isoString}Z")
                instant.atZone(ZoneId.systemDefault()).format(timeFormatter)
            } catch (_: Exception) {
                isoString
            }
        }
    }
}

/**
 * A timeline event chip — Google Calendar style.
 * Compact rounded block with a colored left accent border.
 * Used inside TimelineView positioned at the correct time slot.
 */
@Composable
fun TimelineEventChip(
    event: CalendarEventDto,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val startTime = parseToLocalTime(event.startTime)
    val endTime = parseToLocalTime(event.endTime)

    Surface(
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
        color = accentColor.copy(alpha = 0.15f),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .height(IntrinsicSize.Min),
        ) {
            // ── Left accent line: fills with the elapsed share while the event runs ──
            com.waypoint.app.ui.design.ProgressAccentBar(
                progress = com.waypoint.app.ui.design.eventProgress(event.startTime, event.endTime),
                fillColor = accentColor,
                modifier = Modifier.fillMaxHeight(),
            )

            // ── Content ──
            Column(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .fillMaxWidth(),
            ) {
                Text(
                    text = event.title ?: "Untitled Event",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "$startTime – $endTime",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!event.locationName.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Lucide.LuMapPin,
                            contentDescription = "Location",
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = event.locationName,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * A standalone event card for use outside the timeline (e.g. lists).
 * Uses the same visual language as the timeline chips.
 */
@Composable
fun EventCard(
    event: CalendarEventDto,
    modifier: Modifier = Modifier,
    accentColor: Color = EventColors[0],
) {
    TimelineEventChip(
        event = event,
        accentColor = accentColor,
        modifier = modifier.fillMaxWidth().height(80.dp),
    )
}
