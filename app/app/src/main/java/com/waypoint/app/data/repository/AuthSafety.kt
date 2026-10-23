package com.waypoint.app.data.repository

import kotlinx.coroutines.CancellationException

/** Result of a sign-out. The phone is signed out in both cases; only the first revoked the session at Supabase. */
sealed interface SignOutResult {
    data object RemoteRevoked : SignOutResult
    /** This phone is signed out, but the server could not be reached to revoke the session there. */
    data class LocalOnly(val reason: String) : SignOutResult
}

/** Signing out failed for real: the local session is still there. */
class SignOutFailed(message: String) : Exception(message)

/**
 * Try the remote sign-out; if the network fails, clear the local session anyway. Never reports success
 * unless the local session is verified gone.
 */
suspend fun signOutSafely(
    remote: suspend () -> Unit,
    clearLocal: suspend () -> Unit,
    isCleared: () -> Boolean,
): SignOutResult {
    try {
        remote()
        if (isCleared()) return SignOutResult.RemoteRevoked
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val reason = e.javaClass.simpleName
        try { clearLocal() } catch (c: CancellationException) { throw c } catch (c: Exception) {
            throw SignOutFailed("Could not clear the local session (${c.javaClass.simpleName}).")
        }
        if (!isCleared()) throw SignOutFailed("The local session is still present.")
        return SignOutResult.LocalOnly(reason)
    }
    // remote() returned without error but the session is still present: clear it locally.
    try { clearLocal() } catch (c: CancellationException) { throw c } catch (c: Exception) {
        throw SignOutFailed("Could not clear the local session (${c.javaClass.simpleName}).")
    }
    if (!isCleared()) throw SignOutFailed("The local session is still present.")
    return SignOutResult.LocalOnly("session_not_cleared_by_remote_call")
}

enum class TokenSaveOutcome { Saved, NoToken }

/**
 * Send the Google refresh token to the backend and remember whether it still needs sending.
 * [setPending] is true after a failure or when the session has no token, so a later Sync can retry.
 * Failures propagate to the caller; they are never swallowed here.
 */
suspend fun saveTokenTracked(token: String?, send: suspend (String) -> Unit, setPending: (Boolean) -> Unit): TokenSaveOutcome {
    if (token == null) { setPending(true); return TokenSaveOutcome.NoToken }
    setPending(true)
    send(token)
    setPending(false)
    return TokenSaveOutcome.Saved
}
