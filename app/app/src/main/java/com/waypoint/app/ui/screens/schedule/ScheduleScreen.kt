package com.waypoint.app.ui.screens.schedule

import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Car as LuCar
import com.composables.icons.lucide.RefreshCw as LuRefreshCw
import com.composables.icons.lucide.Trash2 as LuTrash2
import com.composables.icons.lucide.X as LuX

import androidx.compose.foundation.layout.height

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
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
    loading: Boolean = false, loadError: String? = null, onRetry: () -> Unit = onSync, weekShape: WeekShape? = null,
    onEventLongPress: (CalendarEventDto) -> Unit = {}, onDayLongPress: (LocalDate) -> Unit = {},
    selectionMode: Boolean = false, selectedIds: Set<String> = emptySet(), onToggleSelect: (CalendarEventDto) -> Unit = {},
    onExitSelection: () -> Unit = {}, onDeleteSelected: () -> Unit = {}, onSwipeDelete: (CalendarEventDto) -> Unit = {},
) {
    val days = remember(today) { List(14) { today.plusDays(it.toLong()) } }
    val byDay = remember(events) { events.groupBy { day(it.startTime) } }
    val dayEvents = byDay[selected].orEmpty()
    val missing = dayEvents.count { it.lat == null }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (selectionMode) SelectionHeader(selectedIds.size, onExitSelection, onDeleteSelected)
        else ScreenHeader(selected.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH), "Next 14 days") {
            IconButton(onClick = onSync, enabled = !syncing) { Icon(Lucide.LuRefreshCw, "Sync calendar") }
        }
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
        DayStrip(days, byDay.keys, selected, onSelect, onDayLongPress)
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
            androidx.compose.material3.Icon(Lucide.LuCar, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(
                if (selected == today) "Live leave time is on the Today tab" else "Leave time is checked live on the day, not guessed ahead",
                style = WpType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The line a loaded day with places shows ("Live leave time..."), invisible, only when the last load showed it, so rows do not jump on arrival.
        if (loading && events.isEmpty() && weekShape?.carLine == true) Row(
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp).alpha(0f), verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.size(16.dp)); Spacer(Modifier.width(8.dp))
            Text(if (selected == today) "Live leave time is on the Today tab" else "Leave time is checked live on the day, not guessed ahead", style = WpType.meta)
        }
        when {
            loading && events.isEmpty() -> com.waypoint.app.ui.screens.home.components.WeekSkeleton(weekShape)
            loadError != null && events.isEmpty() -> Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(loadError)
                androidx.compose.material3.TextButton(onClick = onRetry) { Text("Retry") }
            }
            events.isEmpty() -> Text("Nothing scheduled this week. If something is missing, tap sync.", Modifier.padding(horizontal = 20.dp))
        }
        dayEvents.forEachIndexed { i, e -> key(e.id) {
            if (selectionMode) EventRow(e, { onToggleSelect(e) }, i, selectionMode = true, selected = e.id in selectedIds)
            else SwipeToDeleteRow(onSwipeDelete = { onSwipeDelete(e) }) {
                EventRow(e, { onEvent(e) }, i, onLongClick = { onEventLongPress(e) })
            }
        } }
        Spacer(Modifier.height(24.dp))
    }
}

/** Contextual header for the selection view (like multi-select in Files/Gallery): close on the
 * left, the selected count, and the bulk delete action. System Back also exits, per Material. */
@Composable
private fun SelectionHeader(count: Int, onClose: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Lucide.LuX, "Stop selecting") }
        Text("$count selected", style = WpType.section, modifier = Modifier.weight(1f))
        IconButton(onClick = onDelete, enabled = count > 0) { Icon(Lucide.LuTrash2, "Delete selected") }
    }
}

/** Gmail-style swipe-right to delete. Dragging right reveals a delete background; past the
 * threshold the caller is asked to confirm, and the row always snaps back in place. Deletion
 * only ever happens from the confirmation dialog, never from the gesture alone (NN/g guidance
 * on destructive contextual swipes). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDeleteRow(onSwipeDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            if (target == SwipeToDismissBoxValue.StartToEnd) onSwipeDelete()
            target == SwipeToDismissBoxValue.Settled
        },
        positionalThreshold = { width -> width * 0.4f },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromEndToStart = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(start = 24.dp),
                contentAlignment = Alignment.CenterStart,
            ) { Icon(Lucide.LuTrash2, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onErrorContainer) }
        },
    ) { content() }
}

@Composable
fun ScheduleScreen(
    onOpenPlaces: () -> Unit,
    vm: ScheduleViewModel = hiltViewModel(),
) {
    val st by vm.state.collectAsState()
    // Re-opening the Week tab redraws the warm cache instantly, then refreshes in the background so edits made elsewhere show up.
    LaunchedEffect(Unit) { vm.refresh() }
    val dbgLoading = debugWeekLoading()
    // DEBUG ONLY synthetic Week states (null in release and whenever no fixture is set). They replace the real state entirely, so they
    // never read the account, the server or the cache, and nothing is written.
    val fx = debugWeekMode()
    // Skeleton rows follow today's list from the last real load on this device and account (times and place flags only). Under a debug fixture
    // the loaded fixture's own shape is used so the two states can be compared. Unknown draws generic rows.
    val shapeCtx = androidx.compose.ui.platform.LocalContext.current
    val shapeKey = remember { WeekShapeCache.key(shapeCtx, vm.accountId()) }
    val cachedShape = remember { if (fx != null) weekShapeOf(debugWeekEvents("loaded"), LocalDate.now()) else shapeKey?.let { WeekShapeCache.read(shapeCtx, it, LocalDate.now()) } }
    LaunchedEffect(st.events, st.loading, st.error) {
        if (shapeKey != null && fx == null && !dbgLoading && !st.loading && st.error == null) LocalDate.now().let { d -> WeekShapeCache.write(shapeCtx, shapeKey, weekShapeOf(st.events, d), d) }
    }
    var selectedEvent by remember { mutableStateOf<CalendarEventDto?>(null) }
    var deleteCandidate by remember { mutableStateOf<CalendarEventDto?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var bulkAsk by remember { mutableStateOf(false) }
    fun exitSelection() { selectionMode = false; selectedIds = emptySet(); bulkAsk = false }
    BackHandler(enabled = selectionMode) { exitSelection() }
    var createForDay by remember { mutableStateOf<LocalDate?>(null) }
    var selectedDay by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(LocalDate.now()) }
    val snack = remember { SnackbarHostState() }
    var lastError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(st.error, st.loading) { if (st.error != null) lastError = st.error else if (st.loading) lastError = null }
    LaunchedEffect(st.message, st.error) {
        (st.message ?: st.error.takeIf { st.events.isNotEmpty() })?.let { snack.showSnackbar(it); vm.clearMessage() }
    }
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        WeekContent(
            LocalDate.now(), if (fx != null) debugWeekEvents(fx) else if (dbgLoading) emptyList() else st.events, selectedDay, { selectedDay = it },
            onEvent = { selectedEvent = it; vm.resetPlan() },
            onSync = { vm.syncCalendar() }, syncing = if (fx != null) fx == "loading" else st.loading || st.syncing || dbgLoading,
            loading = if (fx != null) fx == "loading" else st.loading || dbgLoading,
            loadError = if (fx != null) (if (fx == "error") "Could not load your schedule. (debug fixture)" else null) else lastError,
            onRetry = { vm.refresh() },
            calendarProblem = if (fx != null) false else st.calendarAccessProblem, onReconnect = { vm.reconnectGoogle() },
            weekShape = if (selectedDay == LocalDate.now()) cachedShape else null,
            onEventLongPress = { ev -> selectionMode = true; selectedIds = setOf(ev.id) },
            onDayLongPress = { createForDay = it },
            selectionMode = selectionMode,
            selectedIds = selectedIds,
            onToggleSelect = { ev ->
                val next = if (ev.id in selectedIds) selectedIds - ev.id else selectedIds + ev.id
                if (next.isEmpty()) exitSelection() else selectedIds = next
            },
            onExitSelection = { exitSelection() },
            onDeleteSelected = { bulkAsk = true },
            onSwipeDelete = { ev -> deleteCandidate = ev },
        )
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
    selectedEvent?.let { ev -> EventSheet(ev, st, vm, onClose = { selectedEvent = null }, onOpenPlaces = onOpenPlaces) }
    deleteCandidate?.let { ev ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(ev.title ?: "(No title)") },
            text = { Text("Remove this event from Waypoint? The event in Google Calendar is not touched, and syncing later will not bring it back.") },
            confirmButton = {
                TextButton(onClick = { vm.deleteEvent(ev.id); deleteCandidate = null; selectedEvent = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") } },
        )
    }
    if (bulkAsk && selectedIds.isNotEmpty()) {
        val n = selectedIds.size
        AlertDialog(
            onDismissRequest = { bulkAsk = false },
            title = { Text("Delete $n event" + (if (n == 1) "" else "s") + "?") },
            text = { Text("They are removed from Waypoint only. Google Calendar is not touched, and syncing later will not bring them back.") },
            confirmButton = {
                TextButton(onClick = { vm.deleteEvents(selectedIds.toList()); exitSelection() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { bulkAsk = false }) { Text("Cancel") } },
        )
    }
    createForDay?.let { day ->
        CreateEventDialog(
            day = day, places = st.places, categories = st.categories,
            onDismiss = { createForDay = null },
            onCreate = { title, startMin, endMin, placeId, categoryId ->
                vm.createEvent(day, title, startMin, endMin, placeId, categoryId)
                createForDay = null
            },
        )
    }
}

/** Long-press-a-day event creation: title, start/end time, optional saved place and category. */
@Composable
fun CreateEventDialog(day: LocalDate, places: List<com.waypoint.app.data.model.PlaceDto>, categories: List<com.waypoint.app.data.model.CategoryDto>, onDismiss: () -> Unit, onCreate: (String, Int, Int, String?, Int?) -> Unit) {
    var title by remember { mutableStateOf("") }
    var startText by remember { mutableStateOf("09:00") }
    var endText by remember { mutableStateOf("10:00") }
    var chosenPlace by remember { mutableStateOf<String?>(null) }
    var placeMenu by remember { mutableStateOf(false) }
    var chosenCategory by remember { mutableStateOf<Int?>(null) }
    var catMenu by remember { mutableStateOf(false) }
    fun parseMin(s: String): Int? = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(s.trim())?.let {
        val h = it.groupValues[1].toInt(); val m = it.groupValues[2].toInt()
        if (h in 0..23 && m in 0..59) h * 60 + m else null
    }
    val startMin = parseMin(startText); val endMin = parseMin(endText)
    val valid = title.isNotBlank() && startMin != null && endMin != null && endMin > startMin
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New event - " + day.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))) },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Row {
                    OutlinedTextField(value = startText, onValueChange = { startText = it }, label = { Text("Start") }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(value = endText, onValueChange = { endText = it }, label = { Text("End") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Box {
                    OutlinedButton(onClick = { placeMenu = true }) {
                        Text(places.firstOrNull { it.id == chosenPlace }?.name ?: "No place")
                    }
                    DropdownMenu(expanded = placeMenu, onDismissRequest = { placeMenu = false }) {
                        DropdownMenuItem(text = { Text("No place") }, onClick = { chosenPlace = null; placeMenu = false })
                        places.forEach { p ->
                            DropdownMenuItem(text = { Text(p.name) }, onClick = { chosenPlace = p.id; placeMenu = false })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box {
                    OutlinedButton(onClick = { catMenu = true }) {
                        Text(categories.firstOrNull { it.id == chosenCategory }?.let { "${it.name} (${it.bufferMinutes} min early)" } ?: "No category")
                    }
                    DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                        DropdownMenuItem(text = { Text("No category") }, onClick = { chosenCategory = null; catMenu = false })
                        categories.forEach { c ->
                            DropdownMenuItem(text = { Text("${c.name} (${c.bufferMinutes} min early)") }, onClick = { chosenCategory = c.id; catMenu = false })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(title.trim(), startMin!!, endMin!!, chosenPlace, chosenCategory) }, enabled = valid) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The event quick sheet, shown as a bottom sheet.
 *
 * Swipe-down dismissal is deliberately strict: the card used to vanish on almost any
 * downward brush. Now a short drag settles back with a spring (a tug inside the card),
 * and only a drag well past a third of the sheet, or a fast downward fling, dismisses
 * with the swipe-down animation (see [com.waypoint.app.ui.design.SheetDismiss]). Scrim
 * tap, Back, and the Save/close actions still dismiss immediately: Material requires a
 * non-gesture way out. The other popups in the app are Material dialogs, which have no
 * swipe-to-dismiss gesture, so this sheet is the only place the rule applies. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventSheet(ev: CalendarEventDto, st: ScheduleState, vm: ScheduleViewModel, onClose: () -> Unit, onOpenPlaces: () -> Unit) {
    var sheetHeightPx by remember { mutableIntStateOf(0) }
    var dragVelocityPxS by remember { mutableFloatStateOf(0f) }
    // Holder so confirmValueChange can read the state's own offset even though the lambda
    // is passed to the state's initializer. Reads happen at gesture-settle time, when the
    // state exists.
    val stateRef = remember { arrayOfNulls<SheetState>(1) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            target != SheetValue.Hidden || run {
                val offset = try { stateRef[0]?.requireOffset() } catch (_: Exception) { null } ?: 0f
                com.waypoint.app.ui.design.SheetDismiss.allowDismiss(offset, sheetHeightPx, dragVelocityPxS)
            }
        },
    )
    stateRef[0] = sheetState
    // Track the finger's recent downward speed (px/s, downward positive) so a hard fling
    // dismisses even from a short drag, while a slow short drag always tugs back.
    LaunchedEffect(sheetState) {
        var lastOffset = Float.NaN
        var lastTime = 0L
        snapshotFlow { try { sheetState.requireOffset() } catch (_: Exception) { Float.NaN } }
            .collect { off ->
                val now = System.nanoTime()
                if (!off.isNaN() && !lastOffset.isNaN() && lastTime != 0L) {
                    val dt = (now - lastTime) / 1_000_000_000f
                    if (dt > 0f) dragVelocityPxS = (off - lastOffset) / dt
                }
                if (!off.isNaN()) { lastOffset = off; lastTime = now }
            }
    }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Box(Modifier.onSizeChanged { sheetHeightPx = it.height }) {
        EventSheetContent(
            ev, st.places, st.plan, st.planError, st.planLoading, st.general, st.categories,
            homeLat = st.homeLat, homeLng = st.homeLng,
            onSave = { placeId, applyAll, buffer, categoryId ->
                val title = ev.title ?: ""
                if (placeId != null && (placeId != ev.placeId || applyAll)) {
                    if (applyAll) vm.assignAll(title, placeId, false) else vm.assignOne(ev.id, placeId)
                }
                if (buffer != ev.bufferOverrideMinutes) vm.setBuffer(ev.id, buffer)
                if (categoryId != ev.categoryId) vm.setCategory(ev.id, categoryId)
                onClose()
            },
            onAddPlace = { onClose(); onOpenPlaces() },
            onCheckTraffic = { vm.loadPlan(ev.id) },
            onClearPlace = { vm.clearPlace(ev.id); onClose() },
            modifier = Modifier.navigationBarsPadding(),
            onModeSave = { vm.setMode(ev.id, it) },
        )
        }
    }
}
