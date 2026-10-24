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
    private val _s = MutableStateFlow(PlacesState())
    val state: StateFlow<PlacesState> = _s.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        try { _s.update { it.copy(profile = repo.profile(), places = repo.places(), error = null) } }
        catch (e: Exception) { _s.update { it.copy(error = e.message ?: "Could not load.") } }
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
        catch (e: Exception) { _s.update { it.copy(error = e.message ?: "Could not save home.") } }
    }

    fun addPlace(r: GeocodeResultDto, name: String) = viewModelScope.launch {
        try { repo.addPlace(name, r.displayName, r.lat, r.lng); _s.update { it.copy(results = emptyList()) }; load() }
        catch (e: Exception) { _s.update { it.copy(error = e.message ?: "Could not save place.") } }
    }

    fun deletePlace(id: String) = viewModelScope.launch {
        try { repo.deletePlace(id); load() } catch (e: Exception) { _s.update { it.copy(error = e.message ?: "Could not delete.") } }
    }

    fun setDefaultBuffer(min: Int) = viewModelScope.launch {
        try { _s.update { it.copy(profile = repo.setDefaultBuffer(min)) }; RefreshWorker.runNow(ctx) }
        catch (e: Exception) { _s.update { it.copy(error = e.message ?: "Could not save.") } }
    }
}
