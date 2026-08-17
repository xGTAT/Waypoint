package com.waypoint.app.ui.screens.home.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
 *
 * Handles multiple formats that the backend might send:
 *   - Full offset:  "2026-08-17T14:30:00+00:00"
 *   - UTC Zulu:     "2026-08-17T14:30:00Z"
 *   - No offset:    "2026-08-17T14:30:00" (assumed UTC)
 */
private fun parseToLocalTime(isoString: String): String {
    return try {
        // Try parsing as OffsetDateTime (has timezone info like +00:00)
        val odt = OffsetDateTime.parse(isoString)
        odt.atZoneSameInstant(ZoneId.systemDefault()).format(timeFormatter)
    } catch (_: Exception) {
        try {
            // Try parsing as Instant (handles "Z" suffix)
            val instant = Instant.parse(isoString)
            instant.atZone(ZoneId.systemDefault()).format(timeFormatter)
        } catch (_: Exception) {
            try {
                // Fallback: treat as UTC if no timezone info
                val instant = Instant.parse("${isoString}Z")
                instant.atZone(ZoneId.systemDefault()).format(timeFormatter)
            } catch (_: Exception) {
                isoString // Last resort: show raw string
            }
        }
    }
}

@Composable
fun EventCard(
    event: CalendarEventDto,
    modifier: Modifier = Modifier,
) {
    val startTime = parseToLocalTime(event.startTime)
    val endTime = parseToLocalTime(event.endTime)

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
        ) {
            // ── Title ────────────────────────────────────────
            Text(
                text = event.title ?: "Untitled Event",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(8.dp))

            // ── Time Row ─────────────────────────────────────
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.AccessTime,
                    contentDescription = "Time",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$startTime – $endTime",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ── Location Row ─────────────────────────────────
            if (!event.locationName.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = "Location",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = event.locationName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // ── Category Tag ─────────────────────────────────
            if (!event.categoryName.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Sell,
                        contentDescription = "Category",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = event.categoryName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                    if (event.bufferMinutes != null) {
                        Text(
                            text = " · ${event.bufferMinutes} min buffer",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        }
    }
}
