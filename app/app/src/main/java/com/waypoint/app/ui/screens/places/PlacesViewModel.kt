package com.waypoint.app.ui.screens.places

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waypoint.app.alerts.RefreshWorker
import com.waypoint.app.data.model.GeocodeResultDto
import com.waypoint.app.data.model.PlaceDto
import com.waypoint.app.data.model.ProfileDto
import com.waypoint.app.data.repository.PlanRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlacesState(
    val profile: ProfileDto = ProfileDto(),
    val places: List<PlaceDto> = emptyList(),
    val loaded: Boolean = false,
    val results: List<GeocodeResultDto> = emptyList(),
    val searching: Boolean = false,
    /** A search was submitted, so an empty result list can say "no matches". */
    val searchAttempted: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class PlacesViewModel @Inject constructor(
    private val repo: PlanRepository,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    private val _s = MutableStateFlow(PlacesState(profile = repo.peekProfile() ?: ProfileDto(), places = repo.peekPlaces().orEmpty(), loaded = repo.peekPlaces() != null || repo.peekProfile() != null))
    val state: StateFlow<PlacesState> = _s.asStateFlow()

    private val pending = PlaceDeleteQueue.shared.also {
        PlaceDeleteQueue.repo = repo
        PlaceDeleteQueue.done = { _, e ->
            if (e != null) PlaceDeleteQueue.failure = deleteFailureFor(e)
            load()
        }
    }

    val pendingIds: StateFlow<Set<String>> = pending.ids
    val startedIds: StateFlow<Set<String>> = pending.started

    init {
        // A debug-only populated fixture (see DebugPlacesFixture) so the screen can be
        // photographed without an account. Absent, unset or release builds load for real.
        val fixture = debugPlacesFixture(ctx)
        if (fixture != null) {
            _s.update { it.copy(profile = fixture.profile, places = fixture.places, loaded = true) }
        } else {
            load()
        }
    }

    private var loadFailed = false

    fun load() = viewModelScope.launch {
        try { _s.update { it.copy(profile = repo.profile(), places = repo.places(), error = keepDeleteFailure(if (loadFailed) null else it.error, PlaceDeleteQueue.takeFailure()).also { loadFailed = false }, loaded = true) } }
        catch (e: Exception) { loadFailed = true; _s.update { it.copy(error = if (e is java.io.IOException) "No connection. Check your internet and try again." else "Could not load your places.") } }
    }

    fun search(q: String) = viewModelScope.launch {
        if (q.trim().length < 3) return@launch
        _s.update { it.copy(searching = true, results = emptyList(), error = null, searchAttempted = true) }
        try { _s.update { it.copy(results = repo.search(q.trim()), searching = false) } }
        catch (e: Exception) { _s.update { it.copy(searching = false, error = "Search failed. Try again.") } }
    }

    fun clearResults() = _s.update { it.copy(results = emptyList(), searchAttempted = false, error = null) }

    fun setHome(r: GeocodeResultDto, name: String) = viewModelScope.launch {
        try { _s.update { it.copy(profile = repo.setHome(name, r.displayName, r.lat, r.lng), results = emptyList()) }; RefreshWorker.runNow(ctx) }
        catch (e: Exception) { _s.update { it.copy(error = if (e is java.io.IOException) "No connection. Check your internet and try again." else "Could not save home.") } }
    }

    fun addPlace(r: GeocodeResultDto, name: String) {
        if (saving) return
        saving = true
        val key = intent.keyFor("$name|${r.lat}|${r.lng}")
        viewModelScope.launch {
            try { repo.addPlace(key, name, r.displayName, r.lat, r.lng); intent.clear(); _s.update { it.copy(results = emptyList()) }; load() }
            catch (e: Exception) { _s.update { it.copy(error = if (e is java.io.IOException) "No connection. Check your internet and try again." else "Could not save place.") } }
            finally { saving = false }
        }
    }

    private var saving = false
    private val intent = IntentKey()

    fun deletePlace(id: String) { pending.schedule(id) }

    fun undoDelete(id: String) { pending.undo(id) }

    fun setDefaultBuffer(min: Int) = viewModelScope.launch {
        try { _s.update { it.copy(profile = repo.setDefaultBuffer(min)) }; RefreshWorker.runNow(ctx) }
        catch (e: Exception) { _s.update { it.copy(error = if (e is java.io.IOException) "No connection. Check your internet and try again." else "Could not save.") } }
    }
}

internal const val DELETE_FAILED = "Could not delete place. It is still saved."
internal const val DELETE_IN_USE = "This place is still used by other saved data. It was kept."

/** A later reload must not wipe a failed-delete message that was already shown. */
internal fun deleteFailureFor(e: Throwable?): String = if ((e as? retrofit2.HttpException)?.code() == 409) DELETE_IN_USE else DELETE_FAILED

internal fun keepDeleteFailure(prev: String?, taken: String?): String? = taken ?: prev?.takeIf { it == DELETE_FAILED || it == DELETE_IN_USE }

/** One idempotency key per create intent: reused by retries of the same place, replaced when the intent changes or after success. */
internal class IntentKey {
    private var sig: String? = null
    private var key: String? = null
    fun keyFor(s: String): String { if (s != sig || key == null) { sig = s; key = java.util.UUID.randomUUID().toString() }; return key!! }
    fun clear() { sig = null; key = null }
}

