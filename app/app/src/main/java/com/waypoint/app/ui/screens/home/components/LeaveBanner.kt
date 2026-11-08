package com.waypoint.app.ui.screens.home

import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Car as LuCar
import com.composables.icons.lucide.Bike as LuBike
import com.composables.icons.lucide.Footprints as LuFootprints
import com.composables.icons.lucide.TrainFront as LuTrainFront
import com.composables.icons.lucide.ChevronRight as LuChevronRight
import com.composables.icons.lucide.ChevronUp as LuChevronUp
import com.composables.icons.lucide.Clock as LuClock
import com.composables.icons.lucide.ExternalLink as LuExternalLink

import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateContentSize
import com.waypoint.app.ui.design.wpContentSize
import com.waypoint.app.ui.design.HeroArc
import com.waypoint.app.ui.design.enterRise
import com.waypoint.app.ui.design.WpType
import androidx.compose.material3.*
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.luminance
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
            val ink = MaterialTheme.colorScheme.onTertiaryContainer
            val ctx = LocalContext.current
            val openMaps = { url: String ->
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            Box(modifier.enterRise().fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.tertiaryContainer).wpContentSize()) {
                HeroArc(Modifier.matchParentSize())
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Next: ${p.title ?: "event"} \u00B7 ${start.format(DateTimeFormatter.ofPattern("HH:mm"))}",
                                style = WpType.meta.copy(fontFeatureSettings = "tnum", fontSize = 12.5.sp), color = ink.copy(alpha = 0.85f),
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (mins <= 0) Text("Leave now", style = WpType.heroTime.copy(fontFeatureSettings = "tnum", fontSize = 34.sp, lineHeight = 38.sp), color = ink)
                            else Column {
                                Text("Leave by", style = MaterialTheme.typography.labelMedium, color = ink)
                                Row(verticalAlignment = Alignment.Bottom) {
                                Text(leave.format(DateTimeFormatter.ofPattern("h:mm")),
                                    style = WpType.heroTime.copy(fontFeatureSettings = "tnum", fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-1).sp), color = ink)
                                Text(leave.format(DateTimeFormatter.ofPattern("a")), style = WpType.rowTitle.copy(fontFeatureSettings = "tnum", fontSize = 15.sp), color = ink,
                                    modifier = Modifier.padding(start = 3.dp, bottom = 6.dp))
                                }
                            }
                        }
                        p.usual.mapsUrl?.let { url ->
                            Spacer(Modifier.width(8.dp))
                            MapsChip("Open in Google Maps", { openMaps(url) }, Modifier.padding(end = 22.dp), height = 40.dp, textSp = 14f, iconDp = 14.dp, radius = 14.dp, hPad = 14.dp)
                        }
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically) {
                            Icon(when(p.travelMode) { "bicycle" -> Lucide.LuBike; "pedestrian" -> Lucide.LuFootprints; "metro" -> Lucide.LuTrainFront; else -> Lucide.LuCar }, null, Modifier.size(14.dp), tint = ink)
                            Spacer(Modifier.width(6.dp))
                            Text("${com.waypoint.app.ui.design.estimateSpan(p)} by ${com.waypoint.app.ui.design.modeName(p.travelMode).lowercase()}, " + if (stale) "as of ${checked.format(timeFmt)}" else if (p.travelMode == "metro") "scheduled" else if (p.usual.trafficDelayMinutes >= 3) "+${p.usual.trafficDelayMinutes} min traffic" else "light traffic",
                                style = WpType.rowSub.copy(fontFeatureSettings = "tnum", fontSize = 13.sp), color = ink, maxLines = 2)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Lucide.LuClock, null, Modifier.size(14.dp), tint = ink)
                            Spacer(Modifier.width(6.dp))
                            Text("${p.bufferMinutes} min early", style = WpType.rowSub.copy(fontFeatureSettings = "tnum", fontSize = 13.sp), color = ink)
                        }
                    }
                    if (stale) Text("Traffic checked ${checked.format(timeFmt)}, ${Duration.between(checked.toInstant(), java.time.Instant.now()).toMinutes()} min ago. Traffic may have changed since.", style = WpType.meta.copy(fontFeatureSettings = "tnum", fontSize = 11.5.sp), color = ink, modifier = Modifier.padding(top = 6.dp))
        ExactAlarmNote(ink)
                    Box(
                        Modifier.padding(top = 2.dp).fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { open = !open },
                        contentAlignment = Alignment.Center,
                    ) {
                      Surface(shape = RoundedCornerShape(12.dp), color = ink.copy(alpha = 0.16f), contentColor = ink, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.heightIn(min = 36.dp).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            val alt = p.alternative
                            Text(
                                if (alt != null) (if (stale) "At ${checked.format(timeFmt)}, " else "Busy now, ") + "${alt.label} ${if (stale) "was" else "is"} ${p.usual.travelMinutes - alt.travelMinutes} min faster"
                                else "Details and traffic check",
                                Modifier.weight(1f), style = WpType.rowSub.copy(fontSize = 13.sp), maxLines = 2,
                            )
                            Icon(if (open) Lucide.LuChevronUp else Lucide.LuChevronRight, null, Modifier.size(16.dp))
                        }
                      }
                    }
                    if (!stale) Text(
                        (if (mins > 0) "Leave in " + (if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min") + " \u00B7 " else "") +
                            "checked ${checked.format(timeFmt)} \u00B7 from " + (if (p.origin == "home") "home" else "your location"),
                        style = WpType.meta.copy(fontFeatureSettings = "tnum", fontSize = 11.5.sp), color = ink.copy(alpha = 0.75f), maxLines = 2,
                    )
                    if (open) {
                        val src = when (p.bufferSource) { "event" -> "set for this event"; "category" -> "from its category"; else -> "your general setting" }
                        Text(
                            p.estimateNote + " Early arrival is $src. Starting from " + (if (p.origin == "home") "home." else "your location.") +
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

/** Leave times for the other events today that have a place. Each row uses that event's own plan and Maps link. */
@Composable
fun LaterToday(later: List<LaterPlan>, modifier: Modifier = Modifier, now: ZonedDateTime = ZonedDateTime.now(), first: LaterPlan? = null) {
    if (later.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val ctx = LocalContext.current
    Column(
        modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(20.dp))
            .background(scheme.surfaceVariant).padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Later today \u00B7 routes start from home", style = WpType.meta.copy(fontSize = 11.5.sp), color = scheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
        later.forEach { lp ->
            Surface(shape = RoundedCornerShape(14.dp), color = scheme.outlineVariant, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.heightIn(min = 48.dp).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text(lp.title, style = WpType.rowTitle.copy(fontSize = 14.5.sp), color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val twin = (listOfNotNull(first) + later).takeWhile { it !== lp }.firstOrNull { o ->
                            o.lat != null && o.lng != null && lp.lat != null && lp.lng != null &&
                                "%.5f,%.5f".format(o.lat, o.lng) == "%.5f,%.5f".format(lp.lat, lp.lng)
                        }
                        val samePlace = if (twin != null) "Same place as ${twin.title} \u00B7 " else ""
                        when (val st = lp.state) {
                            is LeavePlanState.Live -> {
                                val p = st.plan
                                val leave = OffsetDateTime.parse(p.leaveAt).atZoneSameInstant(ZoneId.systemDefault())
                                val ageMin = Duration.between(OffsetDateTime.parse(p.computedAt).toInstant(), java.time.Instant.now()).toMinutes()
                                Text(samePlace + (if (ageMin >= 10) "Was " else "Leave by ") + leave.format(timeFmt) + " \u00B7 ${com.waypoint.app.ui.design.estimateSpan(p)} by ${com.waypoint.app.ui.design.modeName(p.travelMode).lowercase()}",
                                    style = WpType.rowSub.copy(fontFeatureSettings = "tnum", fontSize = 12.sp), color = scheme.onSurfaceVariant, maxLines = 3)
                            }
                            is LeavePlanState.Unavailable -> Text(samePlace + st.reason, style = WpType.rowSub.copy(fontSize = 12.sp), color = scheme.onSurfaceVariant)
                            else -> Text(samePlace + "Checking live traffic...", style = WpType.rowSub.copy(fontSize = 12.sp), color = scheme.onSurfaceVariant)
                        }
                    }
                    val url = (lp.state as? LeavePlanState.Live)?.plan?.usual?.mapsUrl
                    if (url != null) {
                        Spacer(Modifier.width(8.dp))
                        MapsChip("Open ${lp.title} in Google Maps", {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        })
                    }
                }
            }
        }
    }
}

/** Small orange Maps button. The label is short on screen; screen readers get the full action. */
@Composable
private fun MapsChip(
    description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 34.dp, textSp: Float = 12.5f, iconDp: androidx.compose.ui.unit.Dp = 12.dp,
    radius: androidx.compose.ui.unit.Dp = 12.dp, hPad: androidx.compose.ui.unit.Dp = 11.dp,
) {
    // The click area is at least 48 x 48 dp. Only the inner chip is drawn, so the look stays compact.
    Box(
        modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(shape = RoundedCornerShape(radius), color = Color(0xFFC94A1B), contentColor = Color.White) {
            Row(Modifier.height(height).padding(horizontal = hPad), verticalAlignment = Alignment.CenterVertically) {
                Text("Maps", style = WpType.rowTitle.copy(fontSize = textSp.sp), maxLines = 1)
                Spacer(Modifier.width(4.dp))
                Icon(Lucide.LuExternalLink, null, Modifier.size(iconDp))
            }
        }
    }
}
