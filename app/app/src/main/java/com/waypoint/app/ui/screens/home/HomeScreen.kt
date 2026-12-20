package com.waypoint.app.ui.screens.home

import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw as LuRefreshCw
import com.composables.icons.lucide.Settings as LuSettings
import com.composables.icons.lucide.TriangleAlert as LuTriangleAlert

import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.clickable

import androidx.compose.ui.draw.alpha

import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.ui.design.EventRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.onSizeChanged
import com.waypoint.app.ui.design.ScreenHeader
import com.waypoint.app.ui.design.SectionHeader
import com.waypoint.app.ui.screens.schedule.EventSheet
import com.waypoint.app.ui.screens.schedule.ScheduleViewModel
import com.waypoint.app.ui.screens.home.components.DepartureCountdown
import com.waypoint.app.ui.screens.home.components.EmptyState
import com.waypoint.app.ui.screens.home.components.TimelineView
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val kickerFormatter = DateTimeFormatter.ofPattern("EEEE d MMM", java.util.Locale.ENGLISH)

/** Today as drawn in the approved mockup. Stateless so it can be rendered in previews. */
@Composable
fun TodayContent(
    today: LocalDate, leave: LeavePlanState, events: List<CalendarEventDto>,
    onSettings: () -> Unit, onRefreshLeave: () -> Unit, onSetPlace: () -> Unit, onEvent: (CalendarEventDto) -> Unit,
    now: ZonedDateTime = ZonedDateTime.now(),
    onSync: () -> Unit = {}, isSyncing: Boolean = false, onBannerDp: (Float) -> Unit = {},
    later: List<LaterPlan> = emptyList(),
    lastSeen: LastLocation? = null,
) {
    val mapEv = events.firstOrNull { it.lat != null && it.lng != null }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
val sheetStart = com.waypoint.app.ui.screens.home.components.HomeLayout.sheetStart(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp)
    val scrollSt = androidx.compose.foundation.rememberScrollState()
val sheetTop = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(sheetStart) }
        val usualPoly = (leave as? LeavePlanState.Live)?.plan?.usual?.polyline.orEmpty()
        val altPoly = (leave as? LeavePlanState.Live)?.plan?.alternative?.polyline.orEmpty()
        val morePoly = later.mapNotNull { (it.state as? LeavePlanState.Live)?.plan?.usual?.polyline }
        // Quiet state: nothing located left to route to, so the map would sit zoomed out on a default spot.
        // Anchor it to where the user was last seen instead, with a "Last seen" pill.
        val lastLoc = if (mapEv == null && usualPoly.isEmpty() && altPoly.isEmpty() && morePoly.isEmpty()) lastSeen else null
    com.waypoint.app.ui.screens.home.components.TodayMap(mapEv?.lat, mapEv?.lng, Modifier.fillMaxSize(), sheetTopDp = sheetTop.targetValue, usual = usualPoly, alt = altPoly, more = morePoly, lastLoc = lastLoc?.let { listOf(it.lat, it.lng) })
        var pillOpen by remember { mutableStateOf(false) }
        // The pill leads with the first event's plan, or the first later plan when the first event has no place.
        if (com.waypoint.app.BuildConfig.DEBUG) {
            val scheme = MaterialTheme.colorScheme
            val hex = { c: androidx.compose.ui.graphics.Color -> String.format("#%02X%02X%02X", (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()) }
            android.util.Log.i(
                "WaypointSurfaces",
                "sheet=${hex(com.waypoint.app.ui.theme.WpSurfaces.sheet(scheme))} " +
                    "card=${hex(com.waypoint.app.ui.theme.WpSurfaces.raised(scheme))} " +
                    "dark=${com.waypoint.app.ui.theme.WpSurfaces.isDark(scheme)}",
            )
        }
        val pillPlan = LaterSelection.pillPlan(leave, later)
        pillPlan?.let { pp ->
            val t = java.time.OffsetDateTime.parse(pp.leaveAt).atZoneSameInstant(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))
            androidx.compose.material3.Surface(
                modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter).padding(top = 48.dp).clickable { pillOpen = !pillOpen }.minimumInteractiveComponentSize().zIndex(10f).alpha(if (scrollSt.value > 40) 0f else 1f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp
            ) {
                val pillCtx = androidx.compose.ui.platform.LocalContext.current
                var exactOk by remember { mutableStateOf(com.waypoint.app.alerts.AlertScheduler.exactAllowed(pillCtx)) }
                var notifOk by remember { mutableStateOf(com.waypoint.app.alerts.Notifier.canNotify(pillCtx)) }
                androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                    exactOk = com.waypoint.app.alerts.AlertScheduler.exactAllowed(pillCtx); notifOk = com.waypoint.app.alerts.Notifier.canNotify(pillCtx)
                    onPauseOrDispose { }
                }
                val missingPerms = com.waypoint.app.alerts.AlertPolicy.missingPermissions(exactOk, notifOk)
                var showPermNote by remember { mutableStateOf(false) }
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    androidx.compose.material3.Text((if (java.time.Duration.between(java.time.OffsetDateTime.parse(pp.computedAt).toInstant(), java.time.Instant.now()).toMinutes() >= 10) "Was $t" else "Leave at $t"), color = MaterialTheme.colorScheme.onSecondaryContainer, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = if (missingPerms.isEmpty()) 16.dp else 6.dp))
                    if (missingPerms.isNotEmpty()) {
                        // Small tappable badge: tap explains which alert permission is off. Its own clickable, so the pill does not toggle.
                        androidx.compose.material3.Icon(Lucide.LuTriangleAlert, contentDescription = "Alert permission warning", tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.minimumInteractiveComponentSize().padding(end = 8.dp).size(18.dp).clickable { showPermNote = true })
                    }
                }
                if (showPermNote) {
                    val note = missingPerms.map { if (it == "exact_alarms") "Exact alarms are off, so leave alerts may arrive a few minutes late." else "Notifications are off, so you won't see leave alerts." }.joinToString("\n") + "\n\nTurn them on from the Places tab, or in Android Settings."
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showPermNote = false },
                        confirmButton = { androidx.compose.material3.TextButton(onClick = { showPermNote = false }) { androidx.compose.material3.Text("OK") } },
                        title = { androidx.compose.material3.Text("Alerts may not reach you") },
                        text = { androidx.compose.material3.Text(note) },
                    )
                }
            }
        }
    if (lastLoc != null && pillPlan == null) {
        // Same pill styling as "Leave at", read-only: where the user was last seen, and when.
        val seenT = java.time.Instant.ofEpochMilli(lastLoc.seenAtMs).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))
        androidx.compose.material3.Surface(
            modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter).padding(top = 48.dp).zIndex(10f).alpha(if (scrollSt.value > 40) 0f else 1f),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp
        ) {
            androidx.compose.material3.Text("Last seen $seenT", color = MaterialTheme.colorScheme.onSecondaryContainer, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 16.dp))
        }
    }
    if (pillOpen && pillPlan != null && scrollSt.value <= 40) { Box(Modifier.align(androidx.compose.ui.Alignment.TopCenter).padding(top = 96.dp, start = 12.dp, end = 12.dp).zIndex(11f)) {
        // Bounded height + scroll so every row (and its Maps button) is reachable at any font size or viewport; the pill above stays put and tapping it collapses the card.
        // Available height = the measured height of this screen's content box (the nav host already ends above the bottom bar and the status bar is padded)
        // minus the 96dp top offset applied to the Box above. No bottom margin: a gap there showed the list text under the card. No forced minimum, so a very small viewport scrolls instead of overflowing.
        androidx.compose.foundation.layout.BoxWithConstraints {
            Column(Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState())) {
                if (leave is LeavePlanState.Live) LeaveBanner(leave, onRefreshLeave, onSetPlace, Modifier, now = now)
            }
        } } }
    var boxHpx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
        Column(Modifier.fillMaxSize().onSizeChanged { boxHpx = it.height }) {
                val sheetScope = androidx.compose.runtime.rememberCoroutineScope()
                val dens = androidx.compose.ui.platform.LocalDensity.current.density
        val reducedMotionOn = com.waypoint.app.ui.design.rememberReducedMotion()
        androidx.activity.compose.PredictiveBackHandler(enabled = sheetTop.value < sheetStart - 1f) { backEvents ->
            val backFrom = sheetTop.value
            try {
                backEvents.collect { ev -> if (!reducedMotionOn) sheetTop.snapTo(backFrom + (sheetStart - backFrom) * ev.progress * 0.4f) }
                sheetTop.animateTo(sheetStart)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                sheetTop.animateTo(backFrom)
                throw e
            }
        }
                Spacer(Modifier.height(sheetTop.value.dp))
    androidx.compose.material3.Surface(Modifier.fillMaxWidth().height(((boxHpx / dens) - sheetTop.value).coerceAtLeast(0f).dp), color = com.waypoint.app.ui.screens.home.components.HomeLayout.sheetColor(), shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = com.waypoint.app.ui.screens.home.components.HomeLayout.SHEET_CORNER_DP.dp, topEnd = com.waypoint.app.ui.screens.home.components.HomeLayout.SHEET_CORNER_DP.dp)) {
    Column(Modifier.verticalScroll(scrollSt)) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxWidth().height(com.waypoint.app.ui.screens.home.components.HomeLayout.HANDLE_ROW_DP.dp)
                            .draggable(
                                orientation = androidx.compose.foundation.gestures.Orientation.Vertical,
                                state = androidx.compose.foundation.gestures.rememberDraggableState { d ->
                                    sheetScope.launch { sheetTop.snapTo((sheetTop.value + d / dens).coerceIn(130f, 560f)) }
                                },
                                onDragStopped = {
                                    sheetScope.launch {
                                        val a = listOf(130f, 260f, sheetStart, 560f).minByOrNull { kotlin.math.abs(it - sheetTop.value) }!!
                                        sheetTop.animateTo(a)
                                    }
                                }
                            )
                            .semantics { contentDescription = "Drag handle"; customActions = listOf(
androidx.compose.ui.semantics.CustomAccessibilityAction("Show more of the list") { sheetScope.launch { sheetTop.animateTo(130f) }; true },
androidx.compose.ui.semantics.CustomAccessibilityAction("Show more of the map") { sheetScope.launch { sheetTop.animateTo(560f) }; true }) },
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.width(com.waypoint.app.ui.screens.home.components.HomeLayout.HANDLE_WIDTH_DP.dp).height(com.waypoint.app.ui.screens.home.components.HomeLayout.HANDLE_HEIGHT_DP.dp).background(
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                                androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
                    }
        ScreenHeader(today.format(kickerFormatter), "Today") {
            IconButton(onClick = onSync, enabled = !isSyncing) {
                if (isSyncing) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Lucide.LuRefreshCw, "Sync calendar")
            }
            IconButton(onClick = onSettings) { Icon(Lucide.LuSettings, "Settings") }
        }
        val bannerDensity = androidx.compose.ui.platform.LocalDensity.current.density
        Box(Modifier.fillMaxWidth().onSizeChanged { onBannerDp(it.height / bannerDensity) }) {
            if (leave !is LeavePlanState.Live) LeaveBanner(leave, onRefreshLeave, onSetPlace, Modifier.padding(horizontal = 20.dp), now = now)
        }
        Spacer(Modifier.height(20.dp))
        val upcoming = upcomingOnly(events)
        SectionHeader("Your day", if (upcoming.isEmpty()) "Nothing left today" else if (upcoming.size == 1) "1 event" else "${upcoming.size} events")
        upcoming.forEachIndexed { i, e -> EventRow(e, { onEvent(e) }, i) }
        Spacer(Modifier.height(24.dp))
    }
    }
    }
    }
}

/** Error state that always offers a way forward: reload from the server, or sync with Google Calendar. */
@Composable
fun SyncErrorBody(message: String, isSyncing: Boolean, onRetry: () -> Unit, onSync: () -> Unit, onReconnect: (() -> Unit)? = null) {
    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
        androidx.compose.material3.Button(onClick = onRetry, enabled = !isSyncing) { Text("Retry") }
        if (onReconnect != null) androidx.compose.material3.OutlinedButton(onClick = onSync, enabled = !isSyncing) {
            if (isSyncing) androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else Text("Sync calendar")
        }
        if (onReconnect != null) androidx.compose.material3.TextButton(onClick = onReconnect, enabled = !isSyncing) { Text("Reconnect Google") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToSettings: () -> Unit,
    onNavigateToSchedule: () -> Unit,
    onOpenPlaces: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
    schedule: ScheduleViewModel = hiltViewModel(),
) {
    // HomeViewModel owns the initial load. Re-entering this retained back-stack
    // entry must not clear its events or start another network/plan request.
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.onVisible() }
    val realUiState by viewModel.uiState.collectAsState()
    val uiState = debugHomeState(realUiState)
    val shapeCtx = androidx.compose.ui.platform.LocalContext.current
    val shapeKey = remember { com.waypoint.app.ui.screens.home.components.HomeShapeCache.key(shapeCtx, viewModel.accountId()) }
    val skeletonShape = remember { debugHomeShape(shapeCtx) ?: shapeKey?.let { com.waypoint.app.ui.screens.home.components.HomeShapeCache.read(shapeCtx, it) } }
    var bannerDp by remember { mutableStateOf<Float?>(null) }
    val loadedCount = (uiState as? HomeUiState.Success)?.events?.size
    androidx.compose.runtime.LaunchedEffect(bannerDp, loadedCount) {
        val b = bannerDp
        if (shapeKey != null && b != null && loadedCount != null && !debugHomeActive(shapeCtx)) {
            com.waypoint.app.ui.screens.home.components.HomeShapeCache.write(shapeCtx, shapeKey, com.waypoint.app.ui.screens.home.components.HomeShape(b, loadedCount))
        }
    }
    val isSyncing by viewModel.isSyncing.collectAsState()
    val leave by viewModel.leave.collectAsState()
    val later by viewModel.later.collectAsState()
    val lastSeen by viewModel.lastSeen.collectAsState()
    val sched by schedule.state.collectAsState()
    var selected by remember { mutableStateOf<CalendarEventDto?>(null) }
    val notice by viewModel.notice.collectAsState()

    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        when (val state = uiState) {
            is HomeUiState.Loading -> com.waypoint.app.ui.screens.home.components.DelayedHomeSkeleton(skeletonShape)
            is HomeUiState.Error -> com.waypoint.app.ui.screens.home.components.ErrorWithMap {
                SyncErrorBody(state.message, isSyncing, onRetry = { viewModel.loadEvents() }, onSync = { viewModel.syncCalendar() },
                    onReconnect = if (state.needsReconnect) ({ viewModel.reconnectGoogle() }) else null)
            }
            is HomeUiState.Success ->
                TodayContent(
                    LocalDate.now(), leave, state.events,
                    onSettings = onNavigateToSettings, onRefreshLeave = { viewModel.refreshLeave() }, onSetPlace = onNavigateToSchedule,
                    onSync = { viewModel.syncCalendar() }, isSyncing = isSyncing, onBannerDp = { bannerDp = it },
                    later = later,
                    lastSeen = lastSeen,
                    onEvent = { selected = it; schedule.refresh() },
                )
        }
        notice?.let { n ->
            androidx.compose.material3.Surface(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(n, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    androidx.compose.material3.TextButton(onClick = { viewModel.dismissNotice() }) { Text("Dismiss") }
                }
            }
        }
    }
    selected?.let { ev ->
        // Closing the pop-up must not reload the day: only an edit inside it does (see onSheetClosed).
        val planVersionAtOpen = remember(ev.id) { viewModel.planVersion() }
        EventSheet(ev, sched, schedule,
            onClose = { selected = null; viewModel.onSheetClosed(planVersionAtOpen) },
            onOpenPlaces = onOpenPlaces)
    }
}


// Today shows only what is still ahead: events already ended are dropped (they stay visible on the Week tab).
private fun upcomingOnly(events: List<com.waypoint.app.data.model.CalendarEventDto>): List<com.waypoint.app.data.model.CalendarEventDto> {
    val now = java.time.OffsetDateTime.now()
    return events.filter { e -> try { !java.time.OffsetDateTime.parse(e.endTime).isBefore(now) } catch (_: Exception) { true } }
}

