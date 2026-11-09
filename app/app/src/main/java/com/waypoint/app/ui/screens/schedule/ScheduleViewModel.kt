package com.waypoint.app.ui.screens.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waypoint.app.alerts.RefreshWorker
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.CategoryDto
import com.waypoint.app.data.model.DispatchPlanDto
import com.waypoint.app.data.model.PlaceDto
import com.waypoint.app.data.repository.AuthRepository
import com.waypoint.app.data.repository.PlanRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import javax.inject.Inject

data class ScheduleState(
    val homeLat: Double? = null,
    val homeLng: Double? = null,
    val loading: Boolean = true,
    val syncing: Boolean = false,
    val events: List<CalendarEventDto> = emptyList(),
    val places: List<PlaceDto> = emptyList(),
    val categories: List<CategoryDto> = emptyList(),
    val error: String? = null,
    val message: String? = null,
    /** Google Calendar is not readable (scope not granted, token missing or revoked). */
    val calendarAccessProblem: Boolean = false,
    val plan: DispatchPlanDto? = null,
    val planError: String? = null,
    val planLoading: Boolean = false,
    /** The user's general early-arrival minutes. */
    val general: Int = 10,
    val loaded: Boolean = false,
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

    fun accountId(): String? = auth.currentUserId

    /**
     * Load the two-week view. The repository serves warm cached data, so
     * re-opening the Week tab is instant and only a cold cache hits the server.
     */
    fun refresh() = viewModelScope.launch {
        if (_state.value.events.isEmpty()) {
            // Warm cache beats the skeleton: draw it now; a stale cache refetches below without blocking.
            val warm = repo.peekRange(14)
            if (warm != null) _state.update { it.copy(events = warm, loading = false, error = null) }
            else _state.update { it.copy(loading = true, error = null) }
        }
        try {
            coroutineScope {
                val eventsD = async { repo.range(14) }
                val placesD = async { repo.places() }
                val catsD = async {
                    try { repo.categories() } catch (e: Exception) { _state.value.categories }
                }
                val generalD = async {
                    try { repo.profile().also { p -> _state.update { it.copy(homeLat=p.homeLat, homeLng=p.homeLng) } }.defaultBufferMinutes } catch (e: Exception) { _state.value.general }
                }
                _state.update {
                    it.copy(loading = false, events = eventsD.await(), places = placesD.await(), categories = catsD.await(), general = generalD.await())
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = friendly(e, "Could not load your schedule.")) }
        }
    }

    fun syncCalendar() = viewModelScope.launch {
        _state.update { it.copy(syncing = true, message = null, calendarAccessProblem = false) }
        try {
            repo.sync()
            val events = repo.range(14)
            _state.update { it.copy(syncing = false, events = events, loaded = true, message = "Calendar synced.") }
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
            _state.update { it.copy(syncing = false, error = friendly(e, "Sync failed.")) }
        }
    }

    /** Re-run Google sign-in so the user can tick the Calendar permission. */
    fun reconnectGoogle() = viewModelScope.launch {
        try { auth.signInWithGoogle() } catch (e: Exception) {
            _state.update { it.copy(error = friendly(e, "Could not open Google sign-in.")) }
        }
    }

    fun assignOne(eventId: String, placeId: String) = viewModelScope.launch {
        run("Location saved.") { repo.assignOne(eventId, placeId) }
    }

    fun assignAll(title: String, placeId: String, onlyMissing: Boolean) = viewModelScope.launch {
        try {
            val n = repo.assignAllWithTitle(placeId, title, onlyMissing)
            reload("Location set on $n events.")
        } catch (e: Exception) { _state.update { it.copy(error = friendly(e, "Could not save.")) } }
    }

    fun setBuffer(eventId: String, minutes: Int?) = viewModelScope.launch {
        run(if (minutes == null) "Using your general early-arrival time." else "Early arrival set to $minutes min.") {
            repo.setBuffer(eventId, minutes)
        }
    }

    /** Assigns a category to an event (null clears it). The category's early-arrival
     * minutes apply unless the event has its own override. */
    fun setCategory(eventId: String, categoryId: Int?) = viewModelScope.launch {
        run(if (categoryId == null) "Category removed." else "Category saved.") { repo.setEventCategory(eventId, categoryId) }
    }

    fun setMode(eventId: String, mode: String?) = viewModelScope.launch {
        run("Travel mode saved.") { repo.setEventMode(eventId, mode) }
    }

    fun resetPlan() { _state.update { it.copy(plan = null, planError = null, planLoading = false) } }

    /** Long-press add: a manual event on [day] at [startMin]/[endMin] minutes-of-day, optional saved place. */
    fun createEvent(day: java.time.LocalDate, title: String, startMin: Int, endMin: Int, placeId: String?, categoryId: Int? = null) = viewModelScope.launch {
        run("Event added.") {
            val zone = java.time.ZoneId.systemDefault()
            val start = day.atTime(startMin / 60, startMin % 60).atZone(zone).toOffsetDateTime().toString()
            val end = day.atTime(endMin / 60, endMin % 60).atZone(zone).toOffsetDateTime().toString()
            repo.createEvent(title, start, end, placeId, null, categoryId)
        }
    }

    /** Long-press delete: removes the event in Waypoint only (Google is untouched). */
    fun deleteEvent(eventId: String) = viewModelScope.launch {
        run("Event deleted from Waypoint.") { repo.deleteEvent(eventId) }
    }
    /** Bulk delete from the selection view: Waypoint-only (Google is untouched and a later sync
     * does not bring them back). Deletes one by one so one failure does not stop the rest. */
    fun deleteEvents(eventIds: List<String>) = viewModelScope.launch {
        var failed = 0
        for (id in eventIds) {
            try { repo.deleteEvent(id) } catch (_: Exception) { failed++ }
        }
        val done = eventIds.size - failed
        reload(
            when {
                failed == 0 && eventIds.size == 1 -> "Event deleted from Waypoint."
                failed == 0 -> "$done events deleted from Waypoint."
                done == 0 -> "Could not delete those events."
                else -> "$done deleted, $failed could not be deleted."
            }
        )
    }
    fun clearPlace(eventId: String) = viewModelScope.launch {
        run("Place removed.") { repo.clearPlace(eventId) }
    }
    fun loadPlan(eventId: String) = viewModelScope.launch {
        _state.update { it.copy(plan = null, planError = null, planLoading = true) }
        val ev = _state.value.events.firstOrNull { it.id == eventId }
        if (ev != null && ev.lat == null) {
            // No place on the event: the backend would answer 422, so don't call it.
            _state.update { it.copy(planLoading = false, planError = "Add a place to get a live leave time.") }
            return@launch
        }
        try {
            _state.update { it.copy(plan = repo.plan(eventId), planLoading = false) }
        } catch (e: HttpException) {
            _state.update {
                it.copy(planLoading = false, planError = when (e.code()) {
                    422 -> httpDetail(e) ?: "This event can't get a leave time yet."
                    404 -> "The server doesn't know this event. Sync the calendar once."
                    503 -> "Live traffic is unavailable right now, so there is no leave time to show."
                    else -> "Could not get a leave time (${e.code()})."
                })
            }
        } catch (e: Exception) {
            // Never show a cached estimate as if it were live.
            _state.update { it.copy(planLoading = false, planError = "Live traffic is unavailable right now, so there is no leave time to show.") }
        }
    }

    /** Plain-language failure text; never shows a raw exception message such as "HTTP 500". */
    private fun friendly(e: Exception, fallback: String): String = when (e) {
        is HttpException -> (if (e.code() == 401 || e.code() == 403) null else httpDetail(e)) ?: when (e.code()) {
            401, 403 -> "Your session ended. Sign in again."
            in 500..599 -> "The server had a problem. Try again in a moment."
            else -> "$fallback (${e.code()})"
        }
        is java.io.IOException -> "No connection. Check your internet and try again."
        else -> fallback
    }    /** FastAPI puts the reason in a {"detail": "..."} body. */
    private fun httpDetail(e: HttpException): String? = try {
        Regex("\"detail\"\\s*:\\s*\"([^\"]+)\"")
            .find(e.response()?.errorBody()?.string() ?: "")
            ?.groupValues?.get(1)
    } catch (_: Exception) { null }

    fun clearMessage() = _state.update { it.copy(message = null, error = null) }

    private suspend fun run(msg: String, block: suspend () -> Unit) {
        try { block(); reload(msg) } catch (e: Exception) {
            _state.update { it.copy(error = friendly(e, "Could not save.")) }
        }
    }

    private suspend fun reload(msg: String) {
        val events = repo.range(14)
        _state.update { it.copy(events = events, loaded = true, message = msg) }
        RefreshWorker.runNow(ctx)   // re-arm leave alarms with the new place or buffer
    }
}
