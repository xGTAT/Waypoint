package com.waypoint.app.ui.design

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.DispatchPlanDto
import com.waypoint.app.data.model.PlaceDto
import com.waypoint.app.ui.theme.InterFamily
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DayTextStyle
import java.util.Locale

/** Type styles taken from the approved mockups. One family: Inter. */
object WpType {
    val kicker = TextStyle(fontFamily = InterFamily, fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp)
    val title = TextStyle(fontFamily = InterFamily, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp)
    val section = TextStyle(fontFamily = InterFamily, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    val meta = TextStyle(fontFamily = InterFamily, fontSize = 13.sp, fontWeight = FontWeight.Normal)
    val rowTitle = TextStyle(fontFamily = InterFamily, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    val rowSub = TextStyle(fontFamily = InterFamily, fontSize = 14.sp, fontWeight = FontWeight.Normal)
    val time = TextStyle(fontFamily = InterFamily, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    val heroTime = TextStyle(fontFamily = InterFamily, fontSize = 64.sp, lineHeight = 68.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp)
}

private val time24 = DateTimeFormatter.ofPattern("HH:mm")

internal fun localTime(s: String) = OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.systemDefault())

@Composable
fun ScreenHeader(kicker: String, title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(kicker.uppercase(), style = WpType.kicker, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, style = WpType.title)
        }
        trailing?.invoke()
    }
}

@Composable
fun SectionHeader(title: String, meta: String?, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = WpType.section, modifier = Modifier.weight(1f))
        if (meta != null) Text(meta, style = WpType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, size: Int = 44) {
    Box(modifier.size(size.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

/** One event: 24-hour time, accent bar, title, then the place or a "Where is this?" chip. */
@Composable
fun EventRow(ev: CalendarEventDto, onClick: () -> Unit, index: Int = 0) {
    Row(
        Modifier.enterRise(index).fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(localTime(ev.startTime).format(time24), style = WpType.time, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 56.dp).padding(top = 2.dp), maxLines = 1, softWrap = false)
        Box(Modifier.width(4.dp).height(52.dp).clip(RoundedCornerShape(2.dp)).background(
            if (ev.lat != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(ev.title ?: "(No title)", style = WpType.rowTitle)
            Spacer(Modifier.height(6.dp))
            if (ev.lat != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Place, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text((ev.locationName ?: "Location set") + (ev.bufferOverrideMinutes?.let { " Â· $it min early" } ?: ""),
                        style = WpType.rowSub, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else WhereChip()
        }
    }
}

@Composable
fun WhereChip() {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.primary) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Place, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Where is this?", style = WpType.rowSub.copy(fontWeight = FontWeight.Medium))
        }
    }
}

/** The hero card's decorative quarter circle, drawn in the top right corner. */
@Composable
fun HeroArc(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme.primary.copy(alpha = 0.62f)
    Canvas(modifier) { drawCircle(c, radius = 64.dp.toPx(), center = Offset(size.width + 6.dp.toPx(), -6.dp.toPx())) }
}

@Composable
fun DayStrip(days: List<LocalDate>, withEvents: Set<LocalDate>, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(days, key = { it.toString() }) { d ->
            val on = d == selected
            val chipBg by androidx.compose.animation.animateColorAsState(if (on) MaterialTheme.colorScheme.primary else Color.Transparent, if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(WpFastMs), label = "chip")
            val fg by androidx.compose.animation.animateColorAsState(if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(WpFastMs), label = "chipFg")
            Column(
                Modifier.width(60.dp).clip(RoundedCornerShape(18.dp))
                    .background(chipBg)
                    .clickable { onSelect(d) }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(d.dayOfWeek.getDisplayName(DayTextStyle.SHORT, Locale.ENGLISH), style = WpType.meta,
                    color = if (on) fg else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(d.dayOfMonth.toString(), style = WpType.section, color = fg)
                Box(Modifier.padding(top = 4.dp).size(5.dp).clip(CircleShape).background(
                    if (d in withEvents) (if (on) fg else MaterialTheme.colorScheme.primary) else Color.Transparent))
            }
        }
    }
}

/** A rounded settings group. */
@Composable
fun SetupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(vertical = 4.dp), content = content)
    }
}

@Composable
fun SetupRow(
    icon: ImageVector, title: String, subtitle: String?, modifier: Modifier = Modifier,
    divider: Boolean = true, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) {
    Column {
        Row(
            modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(icon)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = WpType.rowTitle)
                if (subtitle != null) Text(subtitle, style = WpType.rowSub, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            trailing?.invoke()
        }
        if (divider) HorizontalDivider(Modifier.padding(start = 74.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

@Composable
fun Chevron() = Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurface)

/** Pill switch as drawn in the mockups: accent track with a dark knob when on. */
@Composable
fun WpSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.background, checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedBorderColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant, uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
    )
}

@Composable
private fun RoundStep(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = MaterialTheme.colorScheme.primary)
    }
}

/**
 * The event quick sheet content (a bottom sheet, not a dialog). Rows: Choose a place, Same for every,
 * Arrive early, Route and traffic, then Save. `general` is the user's general early-arrival minutes.
 */
@Composable
fun EventSheetContent(
    ev: CalendarEventDto, places: List<PlaceDto>, plan: DispatchPlanDto?, planError: String?, planLoading: Boolean, general: Int,
    onSave: (placeId: String?, applyAll: Boolean, buffer: Int?) -> Unit, onAddPlace: () -> Unit, onCheckTraffic: () -> Unit = {}, onClearPlace: () -> Unit = {}, modifier: Modifier = Modifier,
) {
    var chosen by remember { mutableStateOf(ev.placeId) }
    var pickOpen by remember { mutableStateOf(false) }
    var applyAll by remember { mutableStateOf(false) }
    var buffer by remember { mutableIntStateOf(ev.bufferOverrideMinutes ?: general) }
    var routeOpen by remember { mutableStateOf(false) }
    val title = ev.title ?: ""
    val start = localTime(ev.startTime)
    val chosenName = places.firstOrNull { it.id == chosen }?.name ?: ev.locationName
    Column(modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).wpContentSize()) {
        Text(title.ifBlank { "Event" }, style = WpType.title.copy(fontSize = 26.sp))
        Text(start.format(DateTimeFormatter.ofPattern("EEE d MMM \u00B7 h:mm a", Locale.ENGLISH)), style = WpType.rowSub,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        SheetRow(Icons.Outlined.Place, "Choose a place", chosenName ?: "Pick one you saved, or search", onClick = { pickOpen = !pickOpen }) { Chevron() }
        androidx.compose.animation.AnimatedVisibility(pickOpen, enter = if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(WpFastMs, easing = WpEase)) + androidx.compose.animation.fadeIn(), exit = if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(WpFastMs)) + androidx.compose.animation.fadeOut()) {
            Column(Modifier.padding(start = 58.dp, bottom = 6.dp)) {
                places.forEach { p ->
                    Row(Modifier.fillMaxWidth().clickable { chosen = p.id; pickOpen = false }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, Modifier.weight(1f), style = WpType.rowSub.copy(fontWeight = if (chosen == p.id) FontWeight.SemiBold else FontWeight.Normal))
                        if (chosen == p.id) Icon(Icons.Outlined.Check, "Selected", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Text("Add a place", Modifier.clickable(onClick = onAddPlace).padding(vertical = 10.dp), style = WpType.rowSub.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (title.isNotBlank()) {
            SheetRow(Icons.Outlined.CalendarMonth, "Same for every \"$title\"", "Applies to all days") { WpSwitch(applyAll) { applyAll = it } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        SheetRow(Icons.Outlined.Schedule, "Arrive early", "General is $general min") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundStep(Icons.Outlined.Remove, "Less") { buffer = (buffer - 5).coerceAtLeast(0) }
                Text("$buffer", Modifier.widthIn(min = 56.dp), textAlign = TextAlign.Center, style = WpType.section.copy(fontSize = 22.sp))
                RoundStep(Icons.Outlined.Add, "More") { buffer = (buffer + 5).coerceAtMost(60) }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        val routeSub = when {
            planLoading -> "Checking live traffic..."
            plan != null -> "Leave at ${localTime(plan.leaveAt).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))}"
            planError != null -> planError
            ev.lat != null -> "Not checked yet"
            else -> "Shown once a place is set"
        }
        SheetRow(Icons.Outlined.DirectionsCar, "Route and traffic", routeSub, onClick = { routeOpen = !routeOpen }) {
            Icon(Icons.Outlined.ExpandMore, null)
        }
        if (ev.lat != null) Text(if (plan == null) "Check live traffic" else "Check again", Modifier.clickable(enabled = !planLoading, onClick = { routeOpen = true; onCheckTraffic() }).padding(start = 58.dp, top = 2.dp, bottom = 10.dp), style = WpType.rowSub.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
        androidx.compose.animation.AnimatedVisibility(routeOpen && plan != null, enter = if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(WpFastMs, easing = WpEase)) + androidx.compose.animation.fadeIn(), exit = if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(WpFastMs)) + androidx.compose.animation.fadeOut()) {
            if (plan != null) Column(Modifier.padding(start = 58.dp, bottom = 8.dp)) {
                Text(plan.message, style = WpType.rowSub)
                Text("Traffic checked ${localTime(plan.computedAt).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))}", style = WpType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
                plan.alternative?.let { Text("Try ${it.label}: ${it.travelMinutes} min instead of ${plan.usual.travelMinutes} min.", style = WpType.rowSub) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val newBuf = if (buffer == general && ev.bufferOverrideMinutes == null) null else buffer
                onSave(chosen, applyAll, newBuf)
            },
            Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        ) { Text("Save", style = WpType.rowTitle) }
        if (ev.lat != null) Text("No place", Modifier.fillMaxWidth().clickable(onClick = onClearPlace).minimumInteractiveComponentSize(), textAlign = TextAlign.Center, style = WpType.rowSub.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, subtitle: String, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(vertical = 12.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, size = 38)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = WpType.rowTitle)
            Text(subtitle, style = WpType.rowSub, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        trailing()
    }
}
