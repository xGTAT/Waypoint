package com.waypoint.app.data.repository

import com.waypoint.app.data.api.WaypointApi
import com.waypoint.app.data.model.GoogleTokenRequest
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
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

    /** Email of the signed-in account, shown on the Settings account row. Null when signed out. */
    val currentUserEmail: String? get() = supabase.auth.currentUserOrNull()?.email

    /**
     * Observe the current session state.
     * Emits null while Supabase is still loading the session from storage,
     * true once authenticated, and false once we know there's no session.
     * This three-state design prevents the app from kicking users to the
     * login screen during the brief initialization window on cold start.
     */
    val isLoggedIn: Flow<Boolean?> = supabase.auth.sessionStatus.map { status -> debugSkipLogin(gate(status), com.waypoint.app.BuildConfig.DEBUG, debugSkipFlag()) }.distinctUntilChanged()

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

    /** Drops the stored Week skeleton shapes (times and place flags). Called on sign-out and after saved data is deleted. */
    fun clearWeekHints() = com.waypoint.app.ui.screens.schedule.WeekShapeCache.clearAll(ctx)

    /** Sign out. Falls back to clearing the local session when the network is down. */
    suspend fun signOut(): SignOutResult {
        com.waypoint.app.alerts.AlertScheduler.cancelAll(ctx)   // no leave alerts for a signed-out user
        clearWeekHints()   // no per-day schedule hints left on the phone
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

    /**
     * DEBUG BUILDS ONLY (BuildConfig.DEBUG is a compile-time false in release): explicit opt-in so the existing
     * fixtures can be opened on a device that has no session. "skip_login" in the wp_debug_fixture prefs.
     * It only changes which screen the app shows. It creates no session or token, so every request still goes out
     * unauthenticated to the configured server address.
     */
    private fun debugSkipFlag(): Boolean =
        com.waypoint.app.BuildConfig.DEBUG &&
            ctx.getSharedPreferences("wp_debug_fixture", android.content.Context.MODE_PRIVATE).getBoolean("skip_login", false)

    companion object {
        /**
         * Maps the SDK session status to the app gate.
         * RefreshFailure means a stored session exists but the refresh could not finish (offline, or a server 5xx).
         * The SDK keeps retrying it every 10 s. Without this case the gate stayed null and the app showed a blank
         * screen forever when cold-started offline with an expired access token.
         * A refresh the server rejects (4xx, revoked token) clears the session and gives NotAuthenticated, so it
         * still lands on sign-in. During RefreshFailure the SDK exposes no session, so no token is attached to
         * requests and the server decides what is allowed.
         */
        /** Only a signed-out gate can be skipped, only in a debug build, only when the flag is set. */
        internal fun debugSkipLogin(gate: Boolean?, debug: Boolean, flag: Boolean): Boolean? =
            if (gate == false && debug && flag) true else gate

        internal fun gate(status: SessionStatus): Boolean? = when (status) {
            is SessionStatus.Authenticated -> true
            is SessionStatus.NotAuthenticated -> false
            is SessionStatus.RefreshFailure -> true
            else -> null  // Initializing: session still loading from storage
        }
    }
}
