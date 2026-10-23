package com.waypoint.app.ui.screens.schedule

import androidx.compose.foundation.clickable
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
    OutlinedCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ev.title ?: "(No title)", fontWeight = FontWeight.Medium)
                Text(local(ev.startTime).format(timeFmt), style = MaterialTheme.typography.bodySmall)
                if (ev.lat != null) {
                    Text(ev.locationName ?: "Location set", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                } else {
                    Text("Where is this? Tap to set", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            ev.bufferOverrideMinutes?.let { AssistChip(onClick = onClick, label = { Text("${it} min early") }) }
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
                            Text("Leave at ${local(plan.leaveAt).format(timeFmt)}", fontWeight = FontWeight.Bold)
                            Text(plan.message)
                            val alt = plan.alternative
                            if (plan.usual.congested) Text("Your usual route is busy: +${plan.usual.trafficDelayMinutes} min of traffic.")
                            if (alt != null) Text("Try ${alt.label}: ${alt.travelMinutes} min instead of ${plan.usual.travelMinutes} min.")
                            Text("Traffic checked at ${local(plan.computedAt).format(timeFmt)}", style = MaterialTheme.typography.bodySmall)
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
                        RadioButton(selected = chosen == p.id, onClick = { chosen = p.id })
                        Text(p.name)
                    }
                }
                if (title.isNotBlank() && places.isNotEmpty()) item {
                    Row(Modifier.fillMaxWidth().clickable { applyAll = !applyAll }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = applyAll, onCheckedChange = { applyAll = it })
                        Text("Use for every event titled \"$title\" (all days)")
                    }
                }
                item {
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = custom, onCheckedChange = { custom = it })
                        Spacer(Modifier.width(8.dp))
                        Text(if (custom) "Arrive ${buffer.toInt()} min early" else "Use my general early-arrival time")
                    }
                    if (custom) Slider(value = buffer, onValueChange = { buffer = it }, valueRange = 0f..60f, steps = 11)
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
