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
    val homeLat: Double? = null,
    val homeLng: Double? = null,
    val preferredMode: String = "car",
    val modeSaving: Boolean = false,
    val categories: List<CategoryDto> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val loadFailed: Boolean = false,
    val deleteBusy: Boolean = false,
    val deleteMessage: String? = null,
    val isCreating: Boolean = false,
    val createSucceeded: Boolean = false,
    val createError: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepo: PreferencesRepository,
    private val authRepo: AuthRepository,
    private val planRepo: com.waypoint.app.data.repository.PlanRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState(categories=preferencesRepo.peekCategories().orEmpty(), preferredMode=planRepo.peekProfile()?.defaultTravelMode ?: "car", homeLat=planRepo.peekProfile()?.homeLat, homeLng=planRepo.peekProfile()?.homeLng, isLoading=preferencesRepo.peekCategories()==null))
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun accountId(): String? = authRepo.currentUserId

    fun accountEmail(): String? = authRepo.currentUserEmail

    init {
        loadCategories()
    }

    fun loadCategories() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = preferencesRepo.peekCategories()==null)
            try {
                val profile = planRepo.profile()
                val mode = profile.defaultTravelMode
                val categories = preferencesRepo.getCategories()
                _uiState.value = SettingsUiState(categories = categories, isLoading = false, preferredMode = mode, homeLat=profile.homeLat, homeLng=profile.homeLng)
            } catch (e: Exception) {
                _uiState.value = SettingsUiState(
                    isLoading = false,
                    errorMessage = if (e is java.io.IOException) "No connection. Check your internet and try again." else "Could not load your categories.",
                    loadFailed = true,
                )
            }
        }
    }

    fun setPreferredMode(mode: String, ctx: android.content.Context) = viewModelScope.launch {
        if (_uiState.value.modeSaving) return@launch
        _uiState.value = _uiState.value.copy(modeSaving = true, errorMessage = null)
        try {
            val p = planRepo.setPreferredMode(mode)
            _uiState.value = _uiState.value.copy(preferredMode = p.defaultTravelMode)
            com.waypoint.app.alerts.RefreshWorker.runNow(ctx)
        } catch(e: Exception) {
            _uiState.value = _uiState.value.copy(errorMessage = "Could not save preferred mode. Try again.")
        } finally { _uiState.value = _uiState.value.copy(modeSaving = false) }
    }

    private val deleteGuard = SubmitGuard()

    fun deleteSavedData(typed: String) {
        if (!deleteGuard.tryStart()) return
        _uiState.value = _uiState.value.copy(deleteBusy = true, deleteMessage = null)
        viewModelScope.launch {
            val result = try {
                SavedDataDeleter({ planRepo.deleteSavedData(it) }, { planRepo.invalidate(); authRepo.clearWeekHints() }).delete(typed)
            } finally { deleteGuard.finish() }
            _uiState.value = _uiState.value.copy(deleteBusy = false, deleteMessage = result.message())
            if (result != SavedDataDeleteResult.Unavailable && result != SavedDataDeleteResult.WrongPhrase) loadCategories()
        }
    }

    private val createGuard = SubmitGuard()

    fun createCategory(name: String, bufferMinutes: Int) {
        // A second tap while the first create is running is refused; the repository also reuses its key on retry.
        if (!createGuard.tryStart()) return
        _uiState.value = _uiState.value.copy(isCreating = true, createSucceeded = false, createError = null)
        viewModelScope.launch {
            var ok = false
            try {
                preferencesRepo.createCategory(name, bufferMinutes)
                ok = true
                loadCategories()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    createError = createCategoryErrorMessage(e),
                )
            } finally {
                _uiState.value = _uiState.value.copy(isCreating = false, createSucceeded = ok)
                createGuard.finish()
            }
        }
    }

    // Latest save number per category: a failed save only rolls back its own category and only if no newer edit followed.
    private val bufferVersions = mutableMapOf<Int, Int>()
    fun updateBuffer(categoryId: Int, newBuffer: Int) {
        viewModelScope.launch {
            // Optimistic: show the new buffer now, put the old list back if the save fails.
            val previous = _uiState.value.categories.firstOrNull { it.id == categoryId }?.bufferMinutes
            val version = (bufferVersions[categoryId] ?: 0) + 1
            bufferVersions[categoryId] = version
            _uiState.value = _uiState.value.copy(
                categories = withBuffer(_uiState.value.categories, categoryId, newBuffer),
                errorMessage = null,
            )
            try {
                preferencesRepo.updateCategory(categoryId, newBuffer)
                loadCategories()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    categories = rollbackBuffer(_uiState.value.categories, categoryId, previous, version, bufferVersions[categoryId] ?: 0),
                    errorMessage = if (e is java.io.IOException) "No connection. The change was not saved."
                    else "Could not save the change. It was put back.",
                )
            }
        }
    }

    fun deleteCategory(categoryId: Int) {
        viewModelScope.launch {
            try {
                preferencesRepo.deleteCategory(categoryId)
                loadCategories()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(errorMessage = if (e is java.io.IOException) "No connection. Check your internet and try again." else "Could not delete the category.")
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            try {
                com.waypoint.app.ui.screens.places.PlaceDeleteQueue.onSignOut()
            planRepo.invalidate()
        preferencesRepo.onSignOut()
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

/** User-facing text when adding a category fails. Network problems say so; everything else stays generic. */
fun createCategoryErrorMessage(e: Exception): String =
    if (e is java.io.IOException) "No connection. Check your internet and try again."
    else "Could not add the category. Try again in a moment."
