package com.waypoint.app.ui.design

import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.CalendarDays as LuCalendarDays
import com.composables.icons.lucide.Car as LuCar
import com.composables.icons.lucide.Check as LuCheck
import com.composables.icons.lucide.ChevronDown as LuChevronDown
import com.composables.icons.lucide.ChevronRight as LuChevronRight
import com.composables.icons.lucide.Clock as LuClock
import com.composables.icons.lucide.MapPin as LuMapPin
import com.composables.icons.lucide.Minus as LuMinus
import com.composables.icons.lucide.Plus as LuPlus
import com.composables.icons.lucide.Tag as LuTag

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.waypoint.app.data.model.CategoryDto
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

/** How far the day's vertical bar has filled by the end of this event's slice:
 * 0 before it starts (grey), the elapsed share while it runs, 1 once it has ended. */
fun eventProgress(startIso: String, endIso: String, now: java.time.ZonedDateTime = java.time.ZonedDateTime.now()): Float {
    return try {
        val start = OffsetDateTime.parse(startIso).atZoneSameInstant(ZoneId.systemDefault())
        val end = OffsetDateTime.parse(endIso).atZoneSameInstant(ZoneId.systemDefault())
        val total = java.time.Duration.between(start, end).toMillis()
        if (total <= 0 || now.isBefore(start)) 0f
        else if (!now.isBefore(end)) 1f
        else (java.time.Duration.between(start, now).toMillis().toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } catch (_: Exception) { 0f }
}

/** The accent line next to an event. Grey before it starts, partially filled while it
 * runs, fully filled once it has ended, animated smoothly when the tab opens. */
@Composable
fun ProgressAccentBar(progress: Float, fillColor: Color, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(progress) {
        if (reduced) anim.snapTo(progress) else anim.animateTo(progress, androidx.compose.animation.core.tween(900))
    }
    val track = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.width(4.dp).clip(RoundedCornerShape(2.dp))) {
        drawRect(track)
        if (anim.value > 0f) drawRect(fillColor, size = androidx.compose.ui.geometry.Size(size.width, size.height * anim.value))
    }
}

/** Round selection indicator for the multi-select view: an empty circle, filled with a check when selected. */
@Composable
fun SelectionCheck(selected: Boolean, modifier: Modifier = Modifier) {
    val line = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Box(
        modifier.size(24.dp).clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent).border(2.dp, line, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Lucide.LuCheck, "Selected", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
    }
}

/** One event: 24-hour time, progress accent line, title, then the place or a "Where is this?" chip.
 * In selection mode the row shows a check circle and highlights when selected (tap toggles; the
 * caller owns both callbacks). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun EventRow(
    ev: CalendarEventDto, onClick: () -> Unit, index: Int = 0, onLongClick: () -> Unit = {},
    selectionMode: Boolean = false, selected: Boolean = false,
) {
    Row(
        Modifier.enterRise(index).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.background)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (selectionMode) {
            SelectionCheck(selected, Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(14.dp))
        }
        Text(if (ev.isAllDay) "All day" else localTime(ev.startTime).format(time24), style = WpType.time, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 56.dp).padding(top = 2.dp), maxLines = 1, softWrap = false)
        ProgressAccentBar(eventProgress(ev.startTime, ev.endTime), MaterialTheme.colorScheme.primary, Modifier.height(52.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(ev.title ?: "(No title)", style = WpType.rowTitle)
            Spacer(Modifier.height(6.dp))
            if (ev.lat != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.LuMapPin, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text((ev.locationName ?: "Location set") + (ev.bufferOverrideMinutes?.let { " \u00B7 $it min early" } ?: ""),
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
            Icon(Lucide.LuMapPin, null, Modifier.size(16.dp))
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun DayStrip(days: List<LocalDate>, withEvents: Set<LocalDate>, selected: LocalDate, onSelect: (LocalDate) -> Unit, onLongSelect: (LocalDate) -> Unit = {}) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(days, key = { it.toString() }) { d ->
            val on = d == selected
            val chipBg by androidx.compose.animation.animateColorAsState(if (on) MaterialTheme.colorScheme.primary else Color.Transparent, if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(WpFastMs), label = "chip")
            val fg by androidx.compose.animation.animateColorAsState(if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(WpFastMs), label = "chipFg")
            Column(
                Modifier.width(60.dp).clip(RoundedCornerShape(18.dp))
                    .background(chipBg)
                    .combinedClickable(onClick = { onSelect(d) }, onLongClick = { onLongSelect(d) }).padding(vertical = 10.dp),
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
fun Chevron() = Icon(Lucide.LuChevronRight, null, tint = MaterialTheme.colorScheme.onSurface)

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
    categories: List<CategoryDto> = emptyList(),
    onSave: (placeId: String?, applyAll: Boolean, buffer: Int?, categoryId: Int?) -> Unit, onAddPlace: () -> Unit, onCheckTraffic: () -> Unit = {}, onClearPlace: () -> Unit = {}, modifier: Modifier = Modifier, onModeSave: (String?) -> Unit = {},
    homeLat: Double? = null, homeLng: Double? = null,
) {
    var chosenMode by remember(ev.id) { mutableStateOf(ev.travelMode) }
    var chosen by remember { mutableStateOf(ev.placeId) }
    var pickOpen by remember { mutableStateOf(false) }
    var chosenCategory by remember { mutableStateOf(ev.categoryId) }
    var catOpen by remember { mutableStateOf(false) }
    var applyAll by remember { mutableStateOf(true) }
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

        SheetRow(Lucide.LuMapPin, "Choose a place", chosenName ?: "Pick one you saved, or search", onClick = { pickOpen = !pickOpen }) { Chevron() }
        androidx.compose.animation.AnimatedVisibility(pickOpen, enter = if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(WpFastMs, easing = WpEase)) + androidx.compose.animation.fadeIn(), exit = if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(WpFastMs)) + androidx.compose.animation.fadeOut()) {
            Column(Modifier.padding(start = 58.dp, bottom = 6.dp)) {
                places.forEach { p ->
                    Row(Modifier.fillMaxWidth().clickable { chosen = p.id; pickOpen = false }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, Modifier.weight(1f), style = WpType.rowSub.copy(fontWeight = if (chosen == p.id) FontWeight.SemiBold else FontWeight.Normal))
                        if (chosen == p.id) Icon(Lucide.LuCheck, "Selected", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Text("Add a place", Modifier.clickable(onClick = onAddPlace).padding(vertical = 10.dp), style = WpType.rowSub.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (title.isNotBlank()) {
            SheetRow(Lucide.LuCalendarDays, "Same for every \"$title\"", "Applies to all days") { WpSwitch(applyAll) { applyAll = it } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        SheetRow(Lucide.LuTag, "Category", categories.firstOrNull { it.id == chosenCategory }?.let { "${it.name} - arrive ${it.bufferMinutes} min early" } ?: "None - uses your general time", onClick = { catOpen = !catOpen }) { Chevron() }
        androidx.compose.animation.AnimatedVisibility(catOpen, enter = if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(WpFastMs, easing = WpEase)) + androidx.compose.animation.fadeIn(), exit = if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(WpFastMs)) + androidx.compose.animation.fadeOut()) {
            Column(Modifier.padding(start = 58.dp, bottom = 6.dp)) {
                Row(Modifier.fillMaxWidth().clickable { chosenCategory = null; catOpen = false }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("None", Modifier.weight(1f), style = WpType.rowSub.copy(fontWeight = if (chosenCategory == null) FontWeight.SemiBold else FontWeight.Normal))
                    if (chosenCategory == null) Icon(Lucide.LuCheck, "Selected", tint = MaterialTheme.colorScheme.primary)
                }
                categories.forEach { c ->
                    Row(Modifier.fillMaxWidth().clickable { chosenCategory = c.id; catOpen = false }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, Modifier.weight(1f), style = WpType.rowSub.copy(fontWeight = if (chosenCategory == c.id) FontWeight.SemiBold else FontWeight.Normal))
                        if (chosenCategory == c.id) Icon(Lucide.LuCheck, "Selected", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        val modeCtx=androidx.compose.ui.platform.LocalContext.current
        val origin=MetroAvailability.origin(modeCtx,homeLat,homeLng)
        val destination=places.firstOrNull { it.id==chosen }
        ModePicker(chosenMode, "Getting there by", allowDefault = true,
            metroAvailable = MetroAvailability.event(modeCtx, origin.first, origin.second, destination?.lat ?: ev.lat, destination?.lng ?: ev.lng, ev.startTime), onChange = { chosenMode = it })
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        SheetRow(Lucide.LuClock, "Arrive early", "General is $general min") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundStep(Lucide.LuMinus, "Less") { buffer = (buffer - 5).coerceAtLeast(0) }
                Text("$buffer", Modifier.widthIn(min = 56.dp), textAlign = TextAlign.Center, style = WpType.section.copy(fontSize = 22.sp))
                RoundStep(Lucide.LuPlus, "More") { buffer = (buffer + 5).coerceAtMost(60) }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        val routeSub = when {
            planLoading -> "Checking live traffic..."
            plan != null -> "Leave by ${localTime(plan.leaveAt).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))}"
            planError != null -> planError
            ev.lat != null -> "Not checked yet"
            else -> "Shown once a place is set"
        }
        SheetRow(Lucide.LuCar, if (chosenMode == "metro" || plan?.travelMode == "metro") "Scheduled route" else "Route and traffic", routeSub, onClick = { routeOpen = !routeOpen }) {
            Icon(Lucide.LuChevronDown, null)
        }
        if (ev.lat != null) Text(if (plan == null && chosenMode == "metro") "Check scheduled route" else if (plan == null) "Check live traffic" else "Check again", Modifier.clickable(enabled = !planLoading, onClick = { routeOpen = true; onCheckTraffic() }).padding(start = 58.dp, top = 2.dp, bottom = 10.dp), style = WpType.rowSub.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
        androidx.compose.animation.AnimatedVisibility(routeOpen && plan != null, enter = if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(WpFastMs, easing = WpEase)) + androidx.compose.animation.fadeIn(), exit = if (com.waypoint.app.ui.design.rememberReducedMotion()) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(WpFastMs)) + androidx.compose.animation.fadeOut()) {
            if (plan != null) Column(Modifier.padding(start = 58.dp, bottom = 8.dp)) {
                Text(plan.message, style = WpType.rowSub)
                Text(plan.estimateNote, style = WpType.rowSub)
                Text("${if (plan.travelMode == "metro") "Schedule checked" else "Traffic checked"} ${localTime(plan.computedAt).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))}", style = WpType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
                plan.alternative?.let { Text("Try ${it.label}: ${it.travelMinutes} min instead of ${plan.usual.travelMinutes} min.", style = WpType.rowSub) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val newBuf = if (buffer == general && ev.bufferOverrideMinutes == null) null else buffer
                if (chosenMode != ev.travelMode) onModeSave(chosenMode)
                onSave(chosen, applyAll, newBuf, chosenCategory)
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
