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

    private var authzDeferred: kotlinx.coroutines.CompletableDeferred<android.content.Intent?>? = null

    /** Result Intent from the Google permission screen launched by the login screen. */
    fun onAuthorizationResult(data: android.content.Intent?) {
        authzDeferred?.complete(data)
        authzDeferred = null
    }

    fun launchGoogleSignIn(activity: android.app.Activity, launchAuthz: (android.app.PendingIntent) -> Unit) {
        viewModelScope.launch {
            _uiState.value = LoginUiState(isLoading = true)
            try {
                // Native flow: Google's on-device sheets, no browser, no supabase.co.
                authRepository.signInWithGoogleNative(activity) { pendingIntent ->
                    val d = kotlinx.coroutines.CompletableDeferred<android.content.Intent?>()
                    authzDeferred = d
                    launchAuthz(pendingIntent)
                    d.await()
                }
                _uiState.value = LoginUiState(isLoading = false)
            } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
                // User dismissed the account chooser: stay quiet, just stop loading.
                _uiState.value = LoginUiState(isLoading = false)
            } catch (e: androidx.credentials.exceptions.GetCredentialException) {
                // Credential Manager unusable on this device: fall back to the web flow.
                try {
                    authRepository.signInWithGoogle()
                    _uiState.value = LoginUiState(isLoading = false)
                } catch (e2: Exception) {
                    _uiState.value = LoginUiState(
                        errorMessage = e2.message ?: "Could not launch Google Sign-In.",
                    )
                }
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
                // A one-time server auth code cannot be resent once it is spent, so only offer the
                // Sync retry when a retry can actually work (a refresh token is still pending).
                val next = if (authRepository.tokenSavePending) " Then tap Sync to save it again."
                           else " Sign in again to connect Google Calendar."
                authRepository.signInNotice.value = "Signed in, but your Google connection wasn't saved to the Waypoint server. " +
                    com.waypoint.app.data.FailureText.from(e).message + next
            }
        }
    }
}
