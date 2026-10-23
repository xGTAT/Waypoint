package com.waypoint.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waypoint.app.data.model.CategoryDto
import com.waypoint.app.data.repository.AuthRepository
import com.waypoint.app.data.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val categories: List<CategoryDto> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepo: PreferencesRepository,
    private val authRepo: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadCategories()
    }

    fun loadCategories() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            try {
                val categories = preferencesRepo.getCategories()
                _uiState.value = SettingsUiState(categories = categories, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = SettingsUiState(
                    isLoading = false,
                    errorMessage = e.message,
                )
            }
        }
    }

    fun createCategory(name: String, bufferMinutes: Int) {
        viewModelScope.launch {
            try {
                preferencesRepo.createCategory(name, bufferMinutes)
                loadCategories()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(errorMessage = e.message)
            }
        }
    }

    fun updateBuffer(categoryId: Int, newBuffer: Int) {
        viewModelScope.launch {
            try {
                preferencesRepo.updateCategory(categoryId, newBuffer)
                loadCategories()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(errorMessage = e.message)
            }
        }
    }

    fun deleteCategory(categoryId: Int) {
        viewModelScope.launch {
            try {
                preferencesRepo.deleteCategory(categoryId)
                loadCategories()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(errorMessage = e.message)
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            try {
                authRepo.signOut()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // The local session could not be cleared: say so, don't pretend the user is signed out.
                _uiState.value = _uiState.value.copy(errorMessage = "Couldn't sign out: " + (e.message ?: "unknown error") + " Try again.")
            }
        }
    }
}
