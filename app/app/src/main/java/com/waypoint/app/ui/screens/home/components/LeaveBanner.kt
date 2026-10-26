package com.waypoint.app.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateContentSize
import com.waypoint.app.ui.design.wpContentSize
import com.waypoint.app.ui.design.HeroArc
import com.waypoint.app.ui.design.enterRise
import com.waypoint.app.ui.design.WpType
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.outlined.OpenInNew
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
ExactAlarmNote(MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        is LeavePlanState.Unavailable -> Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Column(Modifier.padding(16.dp)) {
                Text("No leave time for \"${state.eventTitle}\"", fontWeight = FontWeight.Bold)
                Text(state.reason)
                Text("Nothing is shown rather than an old estimate.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onRefresh) { Text("Try again") }
ExactAlarmNote(MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        is LeavePlanState.Live -> {
            val p = state.plan
            val leave = OffsetDateTime.parse(p.leaveAt).atZoneSameInstant(ZoneId.systemDefault())
            val checked = OffsetDateTime.parse(p.computedAt).atZoneSameInstant(ZoneId.systemDefault())
            val start = OffsetDateTime.parse(p.eventStart).atZoneSameInstant(ZoneId.systemDefault())
            val mins = Duration.between(now, leave).toMinutes()
        val stale = Duration.between(checked.toInstant(), java.time.Instant.now()).toMinutes() >= 10
            var open by remember { mutableStateOf(false) }
            val ink = MaterialTheme.colorScheme.onSecondaryContainer
            val ctx = LocalContext.current
            val openMaps = { url: String ->
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            Box(modifier.enterRise().fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.secondaryContainer).wpContentSize()) {
                HeroArc(Modifier.matchParentSize())
                Column(Modifier.padding(20.dp)) {
                    Text("Next: ${p.title ?: "event"} \u00B7 ${start.format(DateTimeFormatter.ofPattern("HH:mm"))}",
                        style = WpType.meta.copy(fontFeatureSettings = "tnum", fontSize = 14.sp), color = ink.copy(alpha = 0.85f))
                    if (mins <= 0) Text("Leave now", style = WpType.heroTime.copy(fontFeatureSettings = "tnum", fontSize = 48.sp), color = ink)
                    else Row(verticalAlignment = Alignment.Bottom) {
                        Text(leave.format(DateTimeFormatter.ofPattern("h:mm")), style = WpType.heroTime.copy(fontFeatureSettings = "tnum"), color = ink)
                        Text(leave.format(DateTimeFormatter.ofPattern("a")), style = WpType.rowTitle.copy(fontFeatureSettings = "tnum", fontSize = 22.sp), color = ink,
                            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
                    }
                    if (mins > 0 && java.time.Duration.between(java.time.OffsetDateTime.parse(p.computedAt).toInstant(), java.time.Instant.now()).toMinutes() < 10) Text(
                        (if (java.time.Duration.between(java.time.OffsetDateTime.parse(p.computedAt).toInstant(), java.time.Instant.now()).toMinutes() >= 10) "Earlier estimate: leave in " else "Leave in ") + if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min",
                        style = WpType.rowTitle.copy(fontFeatureSettings = "tnum", fontSize = 19.sp), color = ink,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.DirectionsCar, null, Modifier.size(18.dp), tint = ink)
                            Spacer(Modifier.width(8.dp))
                            Text("${p.usual.travelMinutes} min, " + if (stale) "as of ${checked.format(timeFmt)}" else if (p.usual.trafficDelayMinutes >= 3) "+${p.usual.trafficDelayMinutes} min traffic" else "light traffic",
                                style = WpType.rowSub.copy(fontFeatureSettings = "tnum"), color = ink)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp), tint = ink)
                            Spacer(Modifier.width(8.dp))
                            Text("${p.bufferMinutes} min early", style = WpType.rowSub.copy(fontFeatureSettings = "tnum"), color = ink)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    if (stale) Text("Traffic checked ${checked.format(timeFmt)}, ${Duration.between(checked.toInstant(), java.time.Instant.now()).toMinutes()} min ago. Traffic may have changed since.", style = WpType.meta.copy(fontFeatureSettings = "tnum"), color = ink, modifier = Modifier.padding(top = 8.dp))
        ExactAlarmNote(ink)
                    Surface(
                        onClick = { open = !open }, shape = RoundedCornerShape(16.dp), color = ink.copy(alpha = 0.16f), contentColor = ink,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            val alt = p.alternative
                            Text(
                                if (alt != null) (if (stale) "At ${checked.format(timeFmt)}, " else "Busy now, ") + "${alt.label} ${if (stale) "was" else "is"} ${p.usual.travelMinutes - alt.travelMinutes} min faster"
                                else "Details and traffic check",
                                Modifier.weight(1f), style = WpType.rowSub, maxLines = 2,
                            )
                            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ChevronRight, null)
                        }
                    }
                    p.usual.mapsUrl?.let { url ->
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { openMaps(url) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC94A1B), contentColor = Color.White),
                        ) {
                            Icon(Icons.Outlined.OpenInNew, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                            Text("Open in Google Maps", style = WpType.rowTitle.copy(fontSize = 16.sp))
                        }
                    }
                    if (open) {
                        val src = when (p.bufferSource) { "event" -> "set for this event"; "category" -> "from its category"; else -> "your general setting" }
                        Text(
                            "Early arrival is $src. Starting from " + (if (p.origin == "home") "home." else "your location.") +
                                (p.alternative?.let { " ${it.label}: ${it.travelMinutes} min instead of ${p.usual.travelMinutes}." } ?: ""),
                            Modifier.padding(top = 6.dp), style = WpType.meta, color = ink,
                        )
                        p.alternative?.mapsUrl?.let { url ->
                            TextButton(onClick = { openMaps(url) }, colors = ButtonDefaults.textButtonColors(contentColor = ink)) {
                                Text("Open ${p.alternative.label} in Google Maps (Google may adjust it)")
                            }
                        }
                        TextButton(onClick = onRefresh, colors = ButtonDefaults.textButtonColors(contentColor = ink)) { Text("Refresh traffic") }
                    }
                }
            }
        }
    }
}



@androidx.compose.runtime.Composable
private fun ExactAlarmNote(ink: androidx.compose.ui.graphics.Color) {
    val ctx = LocalContext.current
    if (com.waypoint.app.alerts.AlertScheduler.exactAllowed(ctx)) return
    Text(
        "Alerts may arrive later than planned. Tap to change.",
        style = WpType.rowSub, color = ink,
        modifier = Modifier.fillMaxWidth().clickable {
            if (android.os.Build.VERSION.SDK_INT >= 31) runCatching {
                ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }.minimumInteractiveComponentSize(),
    )
}
