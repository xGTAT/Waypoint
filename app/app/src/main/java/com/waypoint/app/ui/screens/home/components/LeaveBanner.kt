package com.waypoint.app.ui.screens.home

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a")

/** Leave-time banner driven by a live backend plan. Shows an unavailable state instead of an old estimate. */
@Composable
fun LeaveBanner(
    state: LeavePlanState,
    onRefresh: () -> Unit,
    onSetPlace: () -> Unit,
    modifier: Modifier = Modifier,
    now: ZonedDateTime = ZonedDateTime.now(),
) {
    when (state) {
        LeavePlanState.None -> Unit
        LeavePlanState.Loading -> Card(modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp)); Text("Checking live traffic...")
            }
        }
        is LeavePlanState.NeedsLocation -> Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
            Column(Modifier.padding(16.dp)) {
                Text("Where is \"${state.eventTitle}\"?", fontWeight = FontWeight.Bold)
                Text("Add a location to get a leave time.")
                TextButton(onClick = onSetPlace) { Text("Set location") }
            }
        }
        is LeavePlanState.Unavailable -> Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Column(Modifier.padding(16.dp)) {
                Text("No leave time for \"${state.eventTitle}\"", fontWeight = FontWeight.Bold)
                Text(state.reason)
                Text("Nothing is shown rather than an old estimate.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onRefresh) { Text("Try again") }
            }
        }
        is LeavePlanState.Live -> {
            val p = state.plan
            val leave = OffsetDateTime.parse(p.leaveAt).atZoneSameInstant(ZoneId.systemDefault())
            val checked = OffsetDateTime.parse(p.computedAt).atZoneSameInstant(ZoneId.systemDefault())
            val mins = Duration.between(now, leave).toMinutes()
            var open by remember { mutableStateOf(false) }
            val ink = MaterialTheme.colorScheme.onSecondaryContainer
            Card(
                modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = ink),
            ) {
                Column(Modifier.padding(22.dp)) {
                    Text("Next: ${p.title ?: "event"}", style = MaterialTheme.typography.labelLarge, color = ink.copy(alpha = 0.8f))
                    Text(
                        if (mins <= 0) "Leave now" else leave.format(timeFmt),
                        style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold,
                    )
                    if (mins > 0) Text("Leave in $mins min", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DirectionsCar, null, Modifier.size(18.dp))
                        Text("${p.usual.travelMinutes} min" + if (p.usual.trafficDelayMinutes >= 3) ", +${p.usual.trafficDelayMinutes} traffic" else "")
                        Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp))
                        Text("${p.bufferMinutes} min early")
                    }
                    p.alternative?.let {
                        Spacer(Modifier.height(12.dp))
                        Surface(shape = MaterialTheme.shapes.small, color = ink.copy(alpha = 0.14f), contentColor = ink) {
                            Text(
                                "Usual route is busy. ${it.label} takes ${it.travelMinutes} min instead of ${p.usual.travelMinutes}.",
                                Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Traffic checked ${checked.format(timeFmt)}", style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.8f), modifier = Modifier.weight(1f))
                        TextButton(onClick = { open = !open }, colors = ButtonDefaults.textButtonColors(contentColor = ink)) {
                            Text(if (open) "Less" else "Details")
                            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                        }
                    }
                    if (open) {
                        val src = when (p.bufferSource) { "event" -> "set for this event"; "category" -> "from its category"; else -> "your general setting" }
                        Text(
                            "Early arrival is $src. Starting from " + (if (p.origin == "home") "home." else "your location."),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(onClick = onRefresh, colors = ButtonDefaults.textButtonColors(contentColor = ink)) { Text("Refresh traffic") }
                    }
                }
            }
        }
    }
}
