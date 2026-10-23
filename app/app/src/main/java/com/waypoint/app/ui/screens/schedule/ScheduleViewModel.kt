package com.waypoint.app.ui.screens.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waypoint.app.alerts.RefreshWorker
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.DispatchPlanDto
import com.waypoint.app.data.model.PlaceDto
import com.waypoint.app.data.repository.AuthRepository
import com.waypoint.app.data.repository.PlanRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import javax.inject.Inject

data class ScheduleState(
    val loading: Boolean = true,
    val syncing: Boolean = false,
    val events: List<CalendarEventDto> = emptyList(),
    val places: List<PlaceDto> = emptyList(),
    val error: String? = null,
    val message: String? = null,
    /** Google Calendar is not readable (scope not granted, token missing or revoked). */
    val calendarAccessProblem: Boolean = false,
    val plan: DispatchPlanDto? = null,
    val planError: String? = null,
    val planLoading: Boolean = false,
    /** The user's general early-arrival minutes. */
    val general: Int = 10,
)

@HiltViewModel
class ScheduleViewModel @Inject constructor(
    private val repo: PlanRepository,
    private val auth: AuthRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val ctx: android.content.Context,
) : ViewModel() {
    private val _state = MutableStateFlow(ScheduleState())
    val state: StateFlow<ScheduleState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() = viewModelScope.launch {
        _state.update { it.copy(loading = true, error = null) }
        try {
            val events = repo.range(14)
            val places = repo.places()
            val general = try { repo.profile().defaultBufferMinutes } catch (e: Exception) { _state.value.general }
            _state.update { it.copy(loading = false, events = events, places = places, general = general) }
            RefreshWorker.runNow(ctx)
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = e.message ?: "Could not load your schedule.") }
        }
    }

    fun syncCalendar() = viewModelScope.launch {
        _state.update { it.copy(syncing = true, message = null, calendarAccessProblem = false) }
        try {
            repo.sync()
            val events = repo.range(14)
            _state.update { it.copy(syncing = false, events = events, message = "Calendar synced.") }
            RefreshWorker.runNow(ctx)
        } catch (e: HttpException) {
            val problem = e.code() == 409
            _state.update {
                it.copy(
                    syncing = false, calendarAccessProblem = problem,
                    error = if (problem) null else "Sync failed (${e.code()}).",
                )
            }
        } catch (e: Exception) {
            _state.update { it.copy(syncing = false, error = e.message ?: "Sync failed.") }
        }
    }

    /** Re-run Google sign-in so the user can tick the Calendar permission. */
    fun reconnectGoogle() = viewModelScope.launch {
        try { auth.signInWithGoogle() } catch (e: Exception) {
            _state.update { it.copy(error = e.message ?: "Could not open Google sign-in.") }
        }
    }

    fun assignOne(eventId: String, placeId: String) = viewModelScope.launch {
        run("Location saved.") { repo.assignOne(eventId, placeId) }
    }

    fun assignAll(title: String, placeId: String, onlyMissing: Boolean) = viewModelScope.launch {
        try {
            val n = repo.assignAllWithTitle(placeId, title, onlyMissing)
            reload("Location set on $n events.")
        } catch (e: Exception) { _state.update { it.copy(error = e.message ?: "Could not save.") } }
    }

    fun setBuffer(eventId: String, minutes: Int?) = viewModelScope.launch {
        run(if (minutes == null) "Using your general early-arrival time." else "Early arrival set to $minutes min.") {
            repo.setBuffer(eventId, minutes)
        }
    }

    fun loadPlan(eventId: String) = viewModelScope.launch {
        _state.update { it.copy(plan = null, planError = null, planLoading = true) }
        try {
            _state.update { it.copy(plan = repo.plan(eventId), planLoading = false) }
        } catch (e: Exception) {
            // Never show a cached estimate as if it were live.
            _state.update { it.copy(planLoading = false, planError = "Live traffic is unavailable right now, so there is no leave time to show.") }
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null, error = null) }

    private suspend fun run(msg: String, block: suspend () -> Unit) {
        try { block(); reload(msg) } catch (e: Exception) {
            _state.update { it.copy(error = e.message ?: "Could not save.") }
        }
    }

    private suspend fun reload(msg: String) {
        val events = repo.range(14)
        _state.update { it.copy(events = events, message = msg) }
        RefreshWorker.runNow(ctx)   // re-arm leave alarms with the new place or buffer
    }
}
