package com.waypoint.app.ui.screens.home

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
            val mins = Duration.between(ZonedDateTime.now(), leave).toMinutes()
            Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Text(p.title ?: "Next event", style = MaterialTheme.typography.labelLarge)
                    Text(
                        if (mins <= 0) "Leave now" else "Leave at ${leave.format(timeFmt)} (in ${mins} min)",
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    )
                    val src = when (p.bufferSource) { "event" -> "set for this event"; "category" -> "from its category"; else -> "your general setting" }
                    Text("${p.usual.travelMinutes} min drive" +
                        (if (p.usual.trafficDelayMinutes >= 3) " (+${p.usual.trafficDelayMinutes} min traffic)" else "") +
                        " + ${p.bufferMinutes} min early ($src)")
                    p.alternative?.let {
                        Text("Usual route is busy. ${it.label} takes ${it.travelMinutes} min instead of ${p.usual.travelMinutes}.", fontWeight = FontWeight.Medium)
                    }
                    Text(
                        "Live traffic checked ${checked.format(timeFmt)}" + if (p.origin == "home") ", starting from home" else ", starting from your location",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = onRefresh) { Text("Refresh") }
                }
            }
        }
    }
}
