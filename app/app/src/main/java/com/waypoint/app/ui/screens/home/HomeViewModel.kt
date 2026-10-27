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

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val calendarRepository: CalendarRepository,
    private val planRepository: PlanRepository,
    private val authRepository: com.waypoint.app.data.repository.AuthRepository,
    private val preferencesRepository: com.waypoint.app.data.repository.PreferencesRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val ctx: android.content.Context,
) : ViewModel() {

    fun accountId(): String? = authRepository.currentUserId

    private val _leave = MutableStateFlow<LeavePlanState>(LeavePlanState.None)
    val leave: StateFlow<LeavePlanState> = _leave.asStateFlow()

    /** Live-traffic leave time for the next upcoming event. */
    fun loadLeavePlan(events: List<CalendarEventDto>) {
        val now = System.currentTimeMillis()
        val next = events.firstOrNull { OffsetDateTime.parse(it.startTime).toInstant().toEpochMilli() > now }
        if (next == null) { _leave.value = LeavePlanState.None; return }
        val title = next.title ?: "your next event"
        if (next.lat == null) { _leave.value = LeavePlanState.NeedsLocation(title); return }
        viewModelScope.launch {
            _leave.value = LeavePlanState.Loading
            _leave.value = try {
                LeavePlanState.Live(kotlinx.coroutines.withTimeout(15000) { planRepository.plan(next.id) })
            } catch (e: HttpException) {
                LeavePlanState.Unavailable(title, when (e.code()) {
                    503 -> (e.response()?.errorBody()?.string() ?: "").let { b -> if (b.contains("traffic_paused")) "Live traffic is switched off for now." else if (b.contains("traffic_quota")) "Live traffic is paused for now to stay inside the free monthly limit." else "Live traffic is unavailable right now." }
                    400, 422 -> "We could not work out a leave time for this event. Check its location and try again."
                    else -> "Could not get a leave time (${e.code()})."
                })
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
 LeavePlanState.Unavailable(title, "This is taking too long. Try again in a moment.")
 } catch (e: Exception) {
                LeavePlanState.Unavailable(title, "No connection to the Waypoint server.")
            }
        }
    }

    fun refreshLeave() {
        (uiState.value as? HomeUiState.Success)?.let { loadLeavePlan(it.events) }
    }


    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    init {
        loadEvents()
    }

    private var loadJob: kotlinx.coroutines.Job? = null

    fun loadEvents() {
        if (loadJob?.isActive == true) return  // ignore taps while a load is running
        loadJob = viewModelScope.launch {
            _uiState.value = HomeUiState.Loading
            try {
                val events = kotlinx.coroutines.withTimeout(20000) { calendarRepository.getTodaysEvents() }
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
            try { com.waypoint.app.ui.screens.places.PlaceDeleteQueue.onSignOut(); planRepository.invalidate(); preferencesRepository.onSignOut(); authRepository.signOut() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                _uiState.value = HomeUiState.Error("Couldn't sign out: " + (e.message ?: "unknown error"))
            }
        }
    }

    fun syncCalendar() {
        if (!_isSyncing.compareAndSet(false, true)) return  // a sync is already running
        viewModelScope.launch {
            try {
                if (authRepository.tokenSavePending) {  // the last sign-in couldn't hand over the Google token: retry that first
                    authRepository.saveGoogleTokenToBackend()
                    authRepository.signInNotice.value = null
                }
                calendarRepository.syncCalendar()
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
