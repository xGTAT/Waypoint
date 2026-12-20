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

enum class TokenSaveOutcome {
    Saved,

    /** The session holds no Google refresh token to send. Nothing to retry: only a fresh sign-in helps. */
    NoToken,
}

/**
 * Send the Google connection to the backend and remember whether it still needs sending.
 *
 * [retryable] says whether the same value may be sent again after a failure. A Supabase
 * provider_refresh_token may: it is long-lived and re-sending it is harmless. A Google server
 * auth code may not: it is single-use, and the backend exchanges it with Google before it stores
 * anything, so if the request got that far the code is already spent. Resending a spent code only
 * earns invalid_grant, which is the 5xx the Today screen used to show forever.
 *
 * Failures propagate to the caller; they are never swallowed here.
 */
suspend fun saveTokenTracked(
    token: String?,
    retryable: Boolean,
    send: suspend (String) -> Unit,
    setPending: (Boolean) -> Unit,
): TokenSaveOutcome {
    if (token == null) { setPending(false); return TokenSaveOutcome.NoToken }
    setPending(true)
    try {
        send(token)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // A single-use code is spent after the attempt, so it must not be retried: clear the
        // flag that makes Sync resend it, and let the caller say a fresh sign-in is needed.
        if (!retryable) setPending(false)
        throw e
    }
    setPending(false)
    return TokenSaveOutcome.Saved
}

/**
 * The Google hand-off that runs before a calendar sync, then the sync itself.
 *
 * A failed hand-off must never stop the sync: the sync is what reports the real calendar state
 * (connected, or not_connected with a Reconnect button). Before this, a hand-off failure threw
 * out of the sync path, so the first tap showed "Something went wrong on our side" while the
 * sync never ran and the retry (a plain reload) worked.
 *
 * Returns the hand-off failure, if any, so the caller can report it on its own; the sync's own
 * exceptions still propagate unchanged.
 */
suspend fun syncAfterHandoff(
    pendingTokenSave: Boolean,
    saveToken: suspend () -> Unit,
    sync: suspend () -> Unit,
): Throwable? {
    var handoffFailure: Throwable? = null
    if (pendingTokenSave) {
        try {
            saveToken()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handoffFailure = e
        }
    }
    sync()
    return handoffFailure
}
