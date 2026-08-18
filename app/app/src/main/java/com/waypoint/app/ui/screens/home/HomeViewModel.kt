package com.waypoint.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.repository.CalendarRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Success(val events: List<CalendarEventDto>) : HomeUiState
    data class Error(val message: String) : HomeUiState
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val calendarRepository: CalendarRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    init {
        loadEvents()
    }

    fun loadEvents() {
        viewModelScope.launch {
            _uiState.value = HomeUiState.Loading
            try {
                val events = calendarRepository.getTodaysEvents()
                _uiState.value = HomeUiState.Success(events)
            } catch (e: Exception) {
                _uiState.value = HomeUiState.Error(
                    e.message ?: "Failed to load events.",
                )
            }
        }
    }

    fun syncCalendar() {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                calendarRepository.syncCalendar()
                // Reload events after sync without showing loading state
                try {
                    val events = calendarRepository.getTodaysEvents()
                    _uiState.value = HomeUiState.Success(events)
                } catch (e: Exception) {
                    _uiState.value = HomeUiState.Error(
                        e.message ?: "Failed to load events.",
                    )
                }
            } catch (e: Exception) {
                _uiState.value = HomeUiState.Error(
                    e.message ?: "Calendar sync failed.",
                )
            } finally {
                _isSyncing.value = false
            }
        }
    }
}
