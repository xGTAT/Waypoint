package com.waypoint.app.ui.screens.schedule

import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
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
import com.waypoint.app.ui.design.*
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun day(s: String) = OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate()

/** Week tab as drawn in the approved mockup. Stateless so it can be rendered in previews. */
@Composable
fun WeekContent(
    today: LocalDate, events: List<CalendarEventDto>, selected: LocalDate, onSelect: (LocalDate) -> Unit,
    onEvent: (CalendarEventDto) -> Unit, onSync: () -> Unit, syncing: Boolean, calendarProblem: Boolean, onReconnect: () -> Unit,
    loading: Boolean = false, loadError: String? = null, onRetry: () -> Unit = onSync,
) {
    val days = remember(today) { List(14) { today.plusDays(it.toLong()) } }
    val byDay = remember(events) { events.groupBy { day(it.startTime) } }
    val dayEvents = byDay[selected].orEmpty()
    val missing = dayEvents.count { it.lat == null }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(selected.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH), "Next 14 days") {
            IconButton(onClick = onSync, enabled = !syncing) { Icon(Icons.Outlined.Refresh, "Sync calendar") }
        }
        if (syncing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp))
        if (calendarProblem) Card(
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Google Calendar is not connected", fontWeight = FontWeight.Bold)
                Text("Google lets you sign in without sharing your calendar. Reconnect and tick the Calendar permission so Waypoint can read your events.")
                Spacer(Modifier.height(8.dp))
                Button(onClick = onReconnect) { Text("Reconnect Google Calendar") }
            }
        }
        DayStrip(days, byDay.keys, selected, onSelect)
        Spacer(Modifier.height(12.dp))
        SectionHeader(
            selected.format(DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH)),
            when {
                (loading || loadError != null) && events.isEmpty() -> ""
            dayEvents.isEmpty() -> "No events"
                missing > 0 -> "${dayEvents.size} event${if (dayEvents.size == 1) "" else "s"} \u00B7 $missing needs a place"
                else -> "${dayEvents.size} event${if (dayEvents.size == 1) "" else "s"}"
            },
        )
        if (dayEvents.any { it.lat != null }) Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(Icons.Outlined.DirectionsCar, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(
                if (selected == today) "Live leave time is on the Today tab" else "Leave time is checked live on the day, not guessed ahead",
                style = WpType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when {
            loading && events.isEmpty() -> repeat(3) { val showSk = com.waypoint.app.ui.screens.home.components.rememberAfterDelay()
                androidx.compose.material3.Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).height(64.dp).then(com.waypoint.app.ui.screens.home.components.hiddenUntil(showSk)),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                ) {}
            }
            loadError != null && events.isEmpty() -> Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(loadError)
                androidx.compose.material3.TextButton(onClick = onRetry) { Text("Retry") }
            }
            events.isEmpty() -> Text("Nothing scheduled this week. If something is missing, tap sync.", Modifier.padding(horizontal = 20.dp))
        }
        dayEvents.forEachIndexed { i, e -> key(e.id) { EventRow(e, { onEvent(e) }, i) } }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun ScheduleScreen(
    onOpenPlaces: () -> Unit,
    vm: ScheduleViewModel = hiltViewModel(),
) {
    val st by vm.state.collectAsState()
    var selectedEvent by remember { mutableStateOf<CalendarEventDto?>(null) }
    var selectedDay by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(LocalDate.now()) }
    val snack = remember { SnackbarHostState() }
    var lastError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(st.error, st.loading) { if (st.error != null) lastError = st.error else if (st.loading) lastError = null }
    LaunchedEffect(st.message, st.error) {
        (st.message ?: st.error.takeIf { st.events.isNotEmpty() })?.let { snack.showSnackbar(it); vm.clearMessage() }
    }
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        WeekContent(
            LocalDate.now(), st.events, selectedDay, { selectedDay = it },
            onEvent = { selectedEvent = it; vm.resetPlan() },
            onSync = { vm.syncCalendar() }, syncing = st.loading || st.syncing,
            loading = st.loading, loadError = lastError, onRetry = { vm.refresh() },
            calendarProblem = st.calendarAccessProblem, onReconnect = { vm.reconnectGoogle() },
        )
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
    selectedEvent?.let { ev -> EventSheet(ev, st, vm, onClose = { selectedEvent = null }, onOpenPlaces = onOpenPlaces) }
}

/** The event quick sheet, shown as a bottom sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventSheet(ev: CalendarEventDto, st: ScheduleState, vm: ScheduleViewModel, onClose: () -> Unit, onOpenPlaces: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        EventSheetContent(
            ev, st.places, st.plan, st.planError, st.planLoading, st.general,
            onSave = { placeId, applyAll, buffer ->
                val title = ev.title ?: ""
                if (placeId != null && (placeId != ev.placeId || applyAll)) {
                    if (applyAll) vm.assignAll(title, placeId, false) else vm.assignOne(ev.id, placeId)
                }
                if (buffer != ev.bufferOverrideMinutes) vm.setBuffer(ev.id, buffer)
                onClose()
            },
            onAddPlace = { onClose(); onOpenPlaces() },
            onCheckTraffic = { vm.loadPlan(ev.id) },
            onClearPlace = { vm.clearPlace(ev.id); onClose() },
            modifier = Modifier.navigationBarsPadding(),
        )
    }
}
