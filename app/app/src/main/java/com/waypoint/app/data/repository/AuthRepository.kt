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
    private val prefs get() = ctx.getSharedPreferences("waypoint_auth", android.content.Context.MODE_PRIVATE)

    /** Id of the signed-in account, or null when nobody is. Scopes on-device display hints to one account. */
    val currentUserId: String? get() = supabase.auth.currentUserOrNull()?.id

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
    suspend fun saveGoogleTokenToBackend(): TokenSaveOutcome {
        val token = supabase.auth.currentSessionOrNull()?.providerRefreshToken
        return saveTokenTracked(
            token,
            send = { api.saveGoogleToken(body = GoogleTokenRequest(providerRefreshToken = it)) },
            setPending = { prefs.edit().putBoolean("pending_token_save", it).apply() },
        )
    }

    /** True when the last sign-in could not hand the Google token to the backend. */
    val tokenSavePending: Boolean get() = prefs.getBoolean("pending_token_save", false)

    /** Shown once on the login screen after a sign-out that could only clear this phone. */
    /** Set when the sign-in succeeded but the Google token could not be saved on the backend. */
    val signInNotice = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    val signOutNotice = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Sign out. Falls back to clearing the local session when the network is down. */
    suspend fun signOut(): SignOutResult {
        com.waypoint.app.alerts.AlertScheduler.cancelAll(ctx)   // no leave alerts for a signed-out user
        val r = signOutSafely(
            remote = { supabase.auth.signOut() },
            clearLocal = { supabase.auth.clearSession() },
            isCleared = { supabase.auth.currentSessionOrNull() == null },
        )
        signOutNotice.value = if (r is SignOutResult.LocalOnly)
            "Signed out on this phone. Couldn't reach Supabase to end the session there; it will expire on its own." else null
        prefs.edit().putBoolean("pending_token_save", false).apply()
        return r
    }
}
