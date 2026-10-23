package com.waypoint.app.data.repository

import com.waypoint.app.data.api.WaypointApi
import com.waypoint.app.data.model.GoogleTokenRequest
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles all authentication operations.
 *
 * Flow:
 * 1. User signs in via Supabase Custom Tabs OAuth flow (opens a browser).
 * 2. Supabase requests the `calendar.readonly` scope from Google.
 * 3. Supabase receives the Google provider_refresh_token and stores it in the session.
 * 4. We send that provider_refresh_token to the FastAPI backend.
 */
@Singleton
class AuthRepository @Inject constructor(
    private val supabase: SupabaseClient,
    private val api: WaypointApi,
    @dagger.hilt.android.qualifiers.ApplicationContext private val ctx: android.content.Context,
) {
    /**
     * Observe the current session state.
     * Emits null while Supabase is still loading the session from storage,
     * true once authenticated, and false once we know there's no session.
     * This three-state design prevents the app from kicking users to the
     * login screen during the brief initialization window on cold start.
     */
    val isLoggedIn: Flow<Boolean?> = supabase.auth.sessionStatus.map { status ->
        when (status) {
            is SessionStatus.Authenticated -> true
            is SessionStatus.NotAuthenticated -> false
            else -> null  // Initializing — session still loading from storage
        }
    }

    /**
     * Launch the Supabase Web OAuth flow for Google Sign-In.
     * This will open a Chrome Custom Tab.
     */
    suspend fun signInWithGoogle() {
        supabase.auth.signInWith(Google) {
            scopes.add("https://www.googleapis.com/auth/calendar.readonly")
            queryParams["access_type"] = "offline"
            queryParams["prompt"] = "consent"
        }
    }

    /**
     * After a successful OAuth flow, the Supabase session will contain
     * the Google provider_refresh_token. We must send this to the backend
     * so it can sync the calendar offline.
     */
    suspend fun saveGoogleTokenToBackend() {
        val session = supabase.auth.currentSessionOrNull()
        val providerRefreshToken = session?.providerRefreshToken
        
        if (providerRefreshToken != null) {
            api.saveGoogleToken(
                body = GoogleTokenRequest(providerRefreshToken = providerRefreshToken),
            )
        }
    }

    /** Sign out and clear the local session. */
    suspend fun signOut() {
        com.waypoint.app.alerts.AlertScheduler.cancelAll(ctx)   // no leave alerts for a signed-out user
        supabase.auth.signOut()
    }
}
