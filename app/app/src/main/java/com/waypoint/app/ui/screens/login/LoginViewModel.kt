package com.waypoint.app.ui.screens.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.waypoint.app.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    val isLoggedIn = authRepository.isLoggedIn
    val signOutNotice = authRepository.signOutNotice

    fun launchGoogleSignIn() {
        viewModelScope.launch {
            _uiState.value = LoginUiState(isLoading = true)
            try {
                // Launches the Chrome Custom Tab
                authRepository.signInWithGoogle()
                
                // Loading stops once the browser opens
                _uiState.value = LoginUiState(isLoading = false)
            } catch (e: Exception) {
                _uiState.value = LoginUiState(
                    errorMessage = e.message ?: "Could not launch Google Sign-In.",
                )
            }
        }
    }

    fun onLoginSuccess() {
        viewModelScope.launch {
            try {
                // Hand the provider_refresh_token to the FastAPI backend
                authRepository.saveGoogleTokenToBackend()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Not silent: Today shows this and Sync retries the save (authRepository.tokenSavePending).
                authRepository.signInNotice.value = "Signed in, but your Google connection wasn't saved to the Waypoint server. " +
                    com.waypoint.app.data.FailureText.from(e).message + " Then tap Sync to save it again."
            }
        }
    }
}
