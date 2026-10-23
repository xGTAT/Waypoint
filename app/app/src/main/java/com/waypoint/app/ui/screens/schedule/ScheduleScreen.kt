package com.waypoint.app.ui.screens.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.DispatchPlanDto
import com.waypoint.app.data.model.PlaceDto
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dayFmt = DateTimeFormatter.ofPattern("EEEE, MMM d")
private val timeFmt = DateTimeFormatter.ofPattern("h:mm a")

private fun local(s: String) = OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.systemDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    onBack: () -> Unit,
    onOpenPlaces: () -> Unit,
    vm: ScheduleViewModel = hiltViewModel(),
) {
    val st by vm.state.collectAsState()
    var selected by remember { mutableStateOf<CalendarEventDto?>(null) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(st.message, st.error) {
        (st.message ?: st.error)?.let { snack.showSnackbar(it); vm.clearMessage() }
    }
    val missing = st.events.count { it.lat == null }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = { Text("Next 14 days") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = onOpenPlaces) { Icon(Icons.Outlined.Place, "Places") }
                    IconButton(onClick = { vm.syncCalendar() }, enabled = !st.syncing) { Icon(Icons.Outlined.Refresh, "Sync calendar") }
                },
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (st.loading || st.syncing) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (st.calendarAccessProblem) item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Google Calendar is not connected", fontWeight = FontWeight.Bold)
                            Text("Google lets you sign in without sharing your calendar. Reconnect and tick the Calendar permission so Waypoint can read your events.")
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { vm.reconnectGoogle() }) { Text("Reconnect Google Calendar") }
                        }
                    }
                }
                if (missing > 0) item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WarningAmber, null)
                            Spacer(Modifier.width(12.dp))
                            Text("$missing events have no location. Tap one to set where it is. You can apply one place to every event with the same title.")
                        }
                    }
                }
                if (st.events.isEmpty() && !st.loading) item {
                    Text("No events yet. Tap the sync button to import your Google Calendar.")
                }
                val byDay = st.events.groupBy { local(it.startTime).toLocalDate() }
                byDay.forEach { (day, evs) ->
                    item(key = day.toString()) {
                        Text(day.format(dayFmt), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    }
                    items(evs, key = { it.id }) { ev -> EventRow(ev) { selected = ev; vm.loadPlan(ev.id) } }
                }
            }
        }
    }
    selected?.let { ev ->
        EventDialog(ev, st.places, st.plan, st.planError, st.planLoading,
            onAssignOne = vm::assignOne, onAssignAll = vm::assignAll, onSetBuffer = vm::setBuffer,
            onClose = { selected = null }, onOpenPlaces = onOpenPlaces)
    }
}

@Composable
internal fun EventRow(ev: CalendarEventDto, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Text(local(ev.startTime).format(timeFmt), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
        Box(Modifier.width(4.dp).height(44.dp).background(
            if (ev.lat != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ev.title ?: "(No title)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            if (ev.lat != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Place, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                    Text((ev.locationName ?: "Location set") + (ev.bufferOverrideMinutes?.let { " · $it min early" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Place, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Where is this?", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun EventDialog(
    ev: CalendarEventDto, places: List<PlaceDto>, plan: DispatchPlanDto?, planError: String?, planLoading: Boolean,
    onAssignOne: (String, String) -> Unit, onAssignAll: (String, String, Boolean) -> Unit, onSetBuffer: (String, Int?) -> Unit,
    onClose: () -> Unit, onOpenPlaces: () -> Unit,
) {
    var chosen by remember { mutableStateOf(ev.placeId) }
    var applyAll by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(ev.bufferOverrideMinutes != null) }
    var buffer by remember { mutableFloatStateOf((ev.bufferOverrideMinutes ?: 10).toFloat()) }
    val title = ev.title ?: ""
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(ev.title ?: "Event") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    when {
                        planLoading -> Text("Checking live traffic...")
                        plan != null -> {
                            var routeOpen by remember { mutableStateOf(false) }
                            Text("Leave at ${local(plan.leaveAt).format(timeFmt)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("Traffic checked at ${local(plan.computedAt).format(timeFmt)}", style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { routeOpen = !routeOpen }) {
                                Icon(Icons.Outlined.DirectionsCar, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                                Text("Route and traffic"); Icon(if (routeOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                            }
                            if (routeOpen) {
                                val alt = plan.alternative
                                Text(plan.message)
                                if (plan.usual.congested) Text("Your usual route is busy: +${plan.usual.trafficDelayMinutes} min of traffic.")
                                if (alt != null) Text("Try ${alt.label}: ${alt.travelMinutes} min instead of ${plan.usual.travelMinutes} min.")
                            }
                        }
                        planError != null -> Text(planError, color = MaterialTheme.colorScheme.error)
                    }
                }
                item { HorizontalDivider(); Text("Location", style = MaterialTheme.typography.titleSmall) }
                if (places.isEmpty()) item {
                    Text("No saved places yet.")
                    TextButton(onClick = { onClose(); onOpenPlaces() }) { Text("Add a place") }
                }
                items(places, key = { it.id }) { p ->
                    Row(Modifier.fillMaxWidth().clickable { chosen = p.id }, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Place, null, Modifier.padding(12.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(p.name, Modifier.weight(1f), fontWeight = if (chosen == p.id) FontWeight.Bold else FontWeight.Normal)
                        if (chosen == p.id) Icon(Icons.Outlined.Check, "Selected", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (title.isNotBlank() && places.isNotEmpty()) item {
                    Row(Modifier.fillMaxWidth().clickable { applyAll = !applyAll }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Same for every \"$title\" (all days)", Modifier.weight(1f).padding(vertical = 8.dp))
                        Switch(checked = applyAll, onCheckedChange = { applyAll = it })
                    }
                }
                item {
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Schedule, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(if (custom) "Arrive early" else "Use my general early-arrival time", Modifier.weight(1f))
                        Switch(checked = custom, onCheckedChange = { custom = it })
                    }
                    if (custom) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { buffer = (buffer - 5f).coerceAtLeast(0f) }) { Icon(Icons.Outlined.Remove, "Less") }
                        Text("${buffer.toInt()} min", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        FilledTonalIconButton(onClick = { buffer = (buffer + 5f).coerceAtMost(60f) }) { Icon(Icons.Outlined.Add, "More") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val p = chosen
                if (p != null && p != ev.placeId || (p != null && applyAll)) {
                    if (applyAll) onAssignAll(title, p!!, false) else onAssignOne(ev.id, p!!)
                }
                val newBuf = if (custom) buffer.toInt() else null
                if (newBuf != ev.bufferOverrideMinutes) onSetBuffer(ev.id, newBuf)
                onClose()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
