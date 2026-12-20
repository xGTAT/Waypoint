package com.waypoint.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.repository.CalendarRepository
import com.waypoint.app.data.repository.PlanRepository
import com.waypoint.app.data.model.DispatchPlanDto
import retrofit2.HttpException
import java.time.OffsetDateTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Success(val events: List<CalendarEventDto>) : HomeUiState
    data class Error(val message: String, val needsReconnect: Boolean = false) : HomeUiState
}

sealed interface LeavePlanState {
    data object None : LeavePlanState
    data object Loading : LeavePlanState
    data class NeedsLocation(val eventTitle: String) : LeavePlanState
    data class Live(val plan: DispatchPlanDto) : LeavePlanState
    /** No usable live data. Never filled with an old estimate. */
    data class Unavailable(val eventTitle: String, val reason: String) : LeavePlanState
}

/** Leave plan for one later event today, from the backend's own plan for that event. */
data class LaterPlan(val eventId: String, val title: String, val state: LeavePlanState, val lat: Double? = null, val lng: Double? = null)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val calendarRepository: CalendarRepository,
    private val planRepository: PlanRepository,
    private val authRepository: com.waypoint.app.data.repository.AuthRepository,
    private val preferencesRepository: com.waypoint.app.data.repository.PreferencesRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val ctx: android.content.Context,
) : ViewModel() {

    fun accountId(): String? = authRepository.currentUserId

    /** "Start from my location" on: plans from the fresh phone fix; off: always from home. */
    private fun planOrigin() = com.waypoint.app.alerts.OriginPolicy.origin(com.waypoint.app.alerts.OriginModeStore.get(ctx))

    private val _leave = MutableStateFlow<LeavePlanState>(LeavePlanState.None)
    val leave: StateFlow<LeavePlanState> = _leave.asStateFlow()

    private val _lastSeen = MutableStateFlow<LastLocation?>(null)
    val lastSeen: StateFlow<LastLocation?> = _lastSeen.asStateFlow()

    /** Where the user was last seen, for the quiet map state when nothing located is left today. */
    private fun computeLastSeen(events: List<CalendarEventDto>): LastLocation? {
        val startFromLocation = com.waypoint.app.alerts.OriginModeStore.get(ctx)
        if (!startFromLocation) return LastLocationSelection.pick(events, false, null)
        // With the toggle on, the freshest fix is also cached on the device, so the Last seen state
        // still has a point when location is off (or no fix is available) at load; without any fix
        // it falls back to the last located event. With the toggle off nothing is read or written.
        val live = freshestFix()
        if (live != null) com.waypoint.app.alerts.LastSeenStore.write(ctx, live)
        return LastLocationSelection.pick(events, true,
            LastSeenCache.resolve(live, com.waypoint.app.alerts.LastSeenStore.read(ctx)))
    }

    /** Freshest last-known phone fix, or null without the location permission. Never requests a new fix. */
    @android.annotation.SuppressLint("MissingPermission")
    private fun freshestFix(): LastLocation? {
        if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        val lm = ctx.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val loc = lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time } ?: return null
        return LastLocation(loc.latitude, loc.longitude, loc.time)
    }

    private fun planFailure(e: HttpException): String {
        val raw = e.response()?.errorBody()?.string().orEmpty()
        val detail = try { org.json.JSONObject(raw).optString("detail") } catch (_: Exception) { "" }
        if (e.code() == 422 && (detail.startsWith("No metro") || detail.startsWith("No scheduled metro") || detail.startsWith("No transit data"))) return detail
        return when (e.code()) {
                    503 -> raw.let { b -> if (b.contains("traffic_paused")) "Live traffic is switched off for now." else if (b.contains("traffic_quota")) "Live traffic is paused for now to stay inside the free monthly limit." else "Live traffic is unavailable right now." }
                    400, 422 -> raw.let { b -> if (b.contains("home location")) "Set your home location to see routes and leave times from home." else "We could not work out a leave time for this event. Check its location and try again." }
                    else -> "Could not get a leave time (${e.code()})."
    }

    }

    private var planJob: kotlinx.coroutines.Job? = null

    /** Live-traffic leave time for the next upcoming event. */
    fun loadLeavePlan(events: List<CalendarEventDto>) {
        if (DebugRouteFixture.active(ctx)) { applyRouteFixture(); return }
        _lastSeen.value = computeLastSeen(events)
        planJob?.cancel()
        val now = System.currentTimeMillis()
        val skips = com.waypoint.app.alerts.SkipStore.active(ctx, now)
        val next = LaterSelection.next(events, now, skips)
        if (next == null) { _leave.value = LeavePlanState.None; clearLaterPlans(); return }
        val nextStartMs = OffsetDateTime.parse(next.startTime).toInstant().toEpochMilli()
        if (!LaterSelection.planWorthFetching(nextStartMs, now)) {
            _leave.value = LeavePlanState.None; clearLaterPlans()
            scheduleWindowRecheck(nextStartMs, now)
            return
        }
        val title = next.title ?: "your next event"
        if (next.lat == null) { _leave.value = LeavePlanState.NeedsLocation(title); loadLaterPlans(events, null); return }
        loadLaterPlans(events, next.id)
        planJob = viewModelScope.launch {
            _leave.value = LeavePlanState.Loading
            _leave.value = try {
                LeavePlanState.Live(kotlinx.coroutines.withTimeout(15000) { planRepository.plan(next.id, polyline = true, origin = planOrigin()) })
            } catch (e: HttpException) {
                LeavePlanState.Unavailable(title, planFailure(e))
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
 LeavePlanState.Unavailable(title, "This is taking too long. Try again in a moment.")
 } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                LeavePlanState.Unavailable(title, "No connection to the Waypoint server.")
            }
        }
    }

    private var windowJob: kotlinx.coroutines.Job? = null

    /**
     * Re-evaluate once the next event comes inside the live-plan window. Without this a leave time
     * that was too far out stayed absent until something else reloaded the screen, so the pill never
     * appeared by itself.
     */
    private fun scheduleWindowRecheck(startMs: Long, nowMs: Long) {
        windowJob?.cancel()
        val wait = LaterSelection.recheckDelayMs(startMs, nowMs) ?: return
        windowJob = viewModelScope.launch {
            kotlinx.coroutines.delay(wait)
            (uiState.value as? HomeUiState.Success)?.let { loadLeavePlan(it.events) }
        }
    }

    private val _later = MutableStateFlow<List<LaterPlan>>(emptyList())
    val later: StateFlow<List<LaterPlan>> = _later.asStateFlow()
    private var laterJob: kotlinx.coroutines.Job? = null

    /**
     * Plans for the other upcoming events today that have a place: same local day, not the first event,
     * no duplicates. One request per event, read through the backend's short-lived plan cache, so it adds
     * no traffic lookups beyond the ones the alert refresh already makes. Nothing is derived from the first plan.
     */
    private fun loadLaterPlans(events: List<CalendarEventDto>, firstId: String?) {
        laterJob?.cancel()
        val rest = LaterSelection.later(events, firstId, System.currentTimeMillis(), java.time.ZoneId.systemDefault(), com.waypoint.app.alerts.SkipStore.active(ctx))
        if (rest.isEmpty()) { _later.value = emptyList(); return }
        _later.value = rest.map { LaterPlan(it.id, it.title ?: "Event", LeavePlanState.Loading, it.lat, it.lng) }
        laterJob = viewModelScope.launch {
            for (e in rest) {
                val title = e.title ?: "Event"
                val st: LeavePlanState = try {
                    LeavePlanState.Live(kotlinx.coroutines.withTimeout(15000) { planRepository.plan(e.id, polyline = true, origin = planOrigin()) })
                } catch (t: kotlinx.coroutines.TimeoutCancellationException) {
                    LeavePlanState.Unavailable(title, "This is taking too long.")
                } catch (h: HttpException) {
                    LeavePlanState.Unavailable(title, planFailure(h))
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (t: Exception) {
                    LeavePlanState.Unavailable(title, "No leave time right now.")
                }
                _later.value = _later.value.map { if (it.eventId == e.id) it.copy(state = st) else it }
            }
        }
    }

    fun clearLaterPlans() { laterJob?.cancel(); _later.value = emptyList() }

    fun refreshLeave() {
        (uiState.value as? HomeUiState.Success)?.let { loadLeavePlan(it.events) }
    }

    /** Shared plan data version when a pop-up opened; an edit inside it bumps this. */
    fun planVersion(): Int = planRepository.changeVersion

    /**
     * A pop-up was closed. Reload the day only if something inside it changed the shared data;
     * closing it on its own must not re-run the screen's load.
     */
    fun onSheetClosed(versionAtOpen: Int) {
        val reload = sheetCloseNeedsReload(versionAtOpen, planRepository.changeVersion)
        if (com.waypoint.app.BuildConfig.DEBUG) android.util.Log.i("WaypointHome", "sheet_closed reload=$reload")
        if (reload) startLoad(usePrefetch = false, showLoading = false)
    }


    private val _uiState = MutableStateFlow<HomeUiState>(calendarRepository.peekToday()?.let { HomeUiState.Success(it) } ?: HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private var loadedDay: java.time.LocalDate? = null
    private var loadedVersion: Int? = null

    /** Ordinary tab returns reuse data; a new day or an edit elsewhere refreshes in place. */
    fun onVisible() {
        if (uiState.value is HomeUiState.Success && todayNeedsReload(
                loadedDay, java.time.LocalDate.now(), loadedVersion, planRepository.changeVersion)) {
            startLoad(usePrefetch = false, showLoading = false)
        }
    }

    // Initialize before init starts the load, so the in-flight handle is not reset.
    private var loadJob: kotlinx.coroutines.Job? = null

    init {
        startLoad(usePrefetch = true, showLoading = _uiState.value !is HomeUiState.Success)
    }

    /** Debug fixture only (see DebugRouteFixture): synthetic events and plans, no repository, network or worker. */
    private fun applyRouteFixture() {
        val d = DebugRouteFixture.build(DebugRouteFixture.mode(ctx) ?: return, opts = DebugRouteFixture.opts(ctx))
        laterJob?.cancel()
        _uiState.value = HomeUiState.Success(d.events)
        _leave.value = d.first?.let { LeavePlanState.Live(it) } ?: LeavePlanState.NeedsLocation(d.firstTitle ?: "")
        _later.value = d.later
    }

    fun loadEvents() = startLoad(usePrefetch = false)

    /** usePrefetch is true only for the first load from init; refresh, retry and sync never reuse it. */
    private fun startLoad(usePrefetch: Boolean, showLoading: Boolean = true) {
        if (DebugRouteFixture.active(ctx)) { applyRouteFixture(); return }
        if (loadJob?.isActive == true) return  // ignore taps while a load is running
        val pre = if (usePrefetch) HomePrefetch.consume(authRepository.currentUserId) else null
        val day = java.time.LocalDate.now()
        val version = planRepository.changeVersion
        loadJob = viewModelScope.launch {
            if (com.waypoint.app.BuildConfig.DEBUG) android.util.Log.i("WaypointHome", "load_events")
            if (showLoading) _uiState.value = HomeUiState.Loading
            try {
                val events = pre?.await()?.getOrThrow() ?: kotlinx.coroutines.withTimeout(20000) { calendarRepository.getTodaysEvents() }
                loadedDay = day; loadedVersion = version
                _uiState.value = HomeUiState.Success(events); loadLeavePlan(events)
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                _uiState.value = HomeUiState.Error("Waypoint is taking too long to respond. Check your connection and try again.", false)
            } catch (e: Exception) {
                _uiState.value = errorState(e, "Failed to load events.")
            }
        }
    }

    private fun errorState(e: Throwable, fallback: String): HomeUiState.Error =
        com.waypoint.app.data.FailureText.from(e, fallback).let { HomeUiState.Error(it.message, it.needsReconnect) }

    /** Notice from the last sign-in (for example the Google token could not be saved). */
    val notice: StateFlow<String?> = authRepository.signInNotice
    fun dismissNotice() { authRepository.signInNotice.value = null }

    /** Reconnect Google: sign out (works offline), which sends the user to the login screen. */
    fun reconnectGoogle() {
        viewModelScope.launch {
            HomePrefetch.clear()
            try { com.waypoint.app.ui.screens.places.PlaceDeleteQueue.onSignOut(); planRepository.invalidate(); preferencesRepository.onSignOut(); com.waypoint.app.alerts.LastSeenStore.clear(ctx); authRepository.signOut() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                _uiState.value = HomeUiState.Error("Couldn't sign out: " + (e.message ?: "unknown error"))
            }
        }
    }

    fun syncCalendar() {
        if (DebugRouteFixture.active(ctx)) return
        if (!_isSyncing.compareAndSet(false, true)) return  // a sync is already running
        viewModelScope.launch {
            try {
                // The last sign-in couldn't hand over the Google token: retry that first, but never
                // let its failure stop the sync. The sync is what reports the real calendar state;
                // a hand-off 5xx used to surface as the sync's own error while the sync never ran.
                val wasPending = authRepository.tokenSavePending
                val handoffFailure = com.waypoint.app.data.repository.syncAfterHandoff(
                    pendingTokenSave = wasPending,
                    saveToken = { authRepository.saveGoogleTokenToBackend() },
                    sync = { calendarRepository.syncCalendar() },
                )
                if (handoffFailure != null) {
                    authRepository.signInNotice.value =
                        "Your Google connection still isn't saved on the Waypoint server. " +
                            com.waypoint.app.data.FailureText.from(handoffFailure).message
                } else if (wasPending) {
                    authRepository.signInNotice.value = null
                }
                com.waypoint.app.alerts.RefreshWorker.runNow(ctx)
                // Reload events after sync without showing loading state
                try {
                    val events = kotlinx.coroutines.withTimeout(20000) { calendarRepository.getTodaysEvents() }
                    _uiState.value = HomeUiState.Success(events); loadLeavePlan(events)
                } catch (e: Exception) {
                    _uiState.value = errorState(e, "Failed to load events.")
                }
            } catch (e: Exception) {
                _uiState.value = errorState(e, "Calendar sync failed.")
            } finally {
                _isSyncing.value = false
            }
        }
    }
}


