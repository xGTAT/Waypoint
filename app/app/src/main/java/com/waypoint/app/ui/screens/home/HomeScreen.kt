package com.waypoint.app.ui.screens.home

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.ui.design.EventRow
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
    onSync: () -> Unit = {}, isSyncing: Boolean = false,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(today.format(kickerFormatter), "Today") {
            IconButton(onClick = onSync, enabled = !isSyncing) {
                if (isSyncing) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Sync, "Sync calendar")
            }
            IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, "Settings") }
        }
        LeaveBanner(leave, onRefreshLeave, onSetPlace, Modifier.padding(horizontal = 20.dp), now = now)
        Spacer(Modifier.height(20.dp))
        SectionHeader("Your day", if (events.size == 1) "1 event" else "${events.size} events")
        events.forEachIndexed { i, e -> EventRow(e, { onEvent(e) }, i) }
        Spacer(Modifier.height(24.dp))
    }
}

/** Error state that always offers a way forward: reload from the server, or sync with Google Calendar. */
@Composable
fun SyncErrorBody(message: String, isSyncing: Boolean, onRetry: () -> Unit, onSync: () -> Unit, onReconnect: (() -> Unit)? = null) {
    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
        androidx.compose.material3.Button(onClick = onRetry, enabled = !isSyncing) { Text("Retry") }
        androidx.compose.material3.OutlinedButton(onClick = onSync, enabled = !isSyncing) {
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
    val uiState by viewModel.uiState.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val leave by viewModel.leave.collectAsState()
    val sched by schedule.state.collectAsState()
    var selected by remember { mutableStateOf<CalendarEventDto?>(null) }
    val notice by viewModel.notice.collectAsState()

    PullToRefreshBox(
        isRefreshing = isSyncing,
        onRefresh = { viewModel.syncCalendar() },
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        when (val state = uiState) {
            is HomeUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is HomeUiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SyncErrorBody(state.message, isSyncing, onRetry = { viewModel.loadEvents() }, onSync = { viewModel.syncCalendar() },
                    onReconnect = if (state.needsReconnect) ({ viewModel.reconnectGoogle() }) else null)
            }
            is HomeUiState.Success ->
                if (state.events.isEmpty()) EmptyState(onSyncClick = { viewModel.syncCalendar() })
                else TodayContent(
                    LocalDate.now(), leave, state.events,
                    onSettings = onNavigateToSettings, onRefreshLeave = { viewModel.refreshLeave() }, onSetPlace = onNavigateToSchedule,
                    onSync = { viewModel.syncCalendar() }, isSyncing = isSyncing,
                    onEvent = { selected = it; schedule.loadPlan(it.id) },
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
        EventSheet(ev, sched, schedule, onClose = { selected = null; viewModel.loadEvents() }, onOpenPlaces = onOpenPlaces)
    }
}
