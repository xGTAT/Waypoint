package com.waypoint.app.ui.screens.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waypoint.app.alerts.RefreshWorker
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.CategoryDto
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
    /** Google Calendar is not readable: what to say, and the one action that helps. */
    val calendarProblem: CalendarProblem? = null,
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
        _state.update { it.copy(syncing = true, message = null, calendarProblem = null) }
        try {
            repo.sync()
            val events = repo.range(14)
            _state.update { it.copy(syncing = false, events = events, loaded = true, message = "Calendar synced.") }
            RefreshWorker.runNow(ctx)
        } catch (e: HttpException) {
            // A refusal carries the server's code; the screen turns it into the one action that helps.
            val problem = if (e.code() == 409) calendarProblem(refusalCode(e)) else null
            _state.update {
                it.copy(
                    syncing = false, calendarProblem = problem,
                    error = if (problem != null) null else "Sync failed (${e.code()}).",
                )
            }
        } catch (e: Exception) {
            _state.update { it.copy(syncing = false, error = friendly(e, "Sync failed.")) }
        }
    }

    /**
     * Reconnect Google Calendar: sign in again for the Calendar permission, hand the new token to
     * the backend, then sync. Signing in alone left the server without a token, so the Week screen
     * kept answering not_connected however many times he reconnected.
     */
    fun reconnectGoogle() = viewModelScope.launch {
        _state.update { it.copy(syncing = true, error = null, calendarProblem = null) }
        try {
            auth.signInWithGoogle()
            when (auth.saveGoogleTokenToBackend()) {
                com.waypoint.app.data.repository.TokenSaveOutcome.Saved -> {
                    repo.sync()
                    _state.update {
                        it.copy(syncing = false, events = repo.range(14), loaded = true,
                            message = "Google Calendar connected.")
                    }
                    RefreshWorker.runNow(ctx)
                }
                com.waypoint.app.data.repository.TokenSaveOutcome.NoToken -> _state.update {
                    it.copy(syncing = false, calendarProblem = calendarProblem("not_connected"))
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val problem = if (e is HttpException && e.code() == 502) calendarProblem("not_connected")
                          else calendarProblem(null)   // transient: nothing to fix, try again
            _state.update { it.copy(syncing = false, calendarProblem = problem) }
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
    /** The server's refusal code from a 409 body ({"detail":{"code":...}}), or null. */
    private fun refusalCode(e: HttpException): String? = try {
        Regex("\"code\"\\s*:\\s*\"([^\"]+)\"").find(e.response()?.errorBody()?.string().orEmpty())?.groupValues?.get(1)
    } catch (_: Exception) { null }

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
