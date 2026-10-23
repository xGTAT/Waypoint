package com.waypoint.app.data

import retrofit2.HttpException
import java.io.IOException

/** What to tell the user about a failed call, and whether the fix is to reconnect Google (sign out, sign in). */
data class FailureInfo(val message: String, val needsReconnect: Boolean = false)

object FailureText {
    fun from(e: Throwable, fallback: String = "Something went wrong."): FailureInfo = when (e) {
        is HttpException -> fromHttp(e)
        is IOException -> FailureInfo(
            "Can't reach the Waypoint server. Check that the backend is running and Tailscale is connected on both devices, then tap Retry.",
        )
        else -> FailureInfo(e.message?.takeIf { it.isNotBlank() } ?: fallback)
    }

    private fun fromHttp(e: HttpException): FailureInfo {
        val body = try { e.response()?.errorBody()?.string().orEmpty() } catch (_: Exception) { "" }
        return when {
            e.code() == 409 && body.contains("token_unreadable") -> FailureInfo(
                "The server can't read your saved Google connection (its encryption key changed). Reconnect Google: sign out, then sign in again.", true,
            )
            e.code() == 409 && (body.contains("not_connected") || body.contains("access_denied") || body.contains("access_revoked")) -> FailureInfo(
                "Google Calendar isn't connected. Reconnect Google and tick the Calendar permission.", true,
            )
            e.code() == 401 -> FailureInfo("Your session has expired. Sign in again.", true)
            e.code() >= 500 -> FailureInfo("The Waypoint server had an error (${e.code()}). Check its log, then tap Retry.")
            else -> FailureInfo("The server rejected the request (${e.code()}).")
        }
    }
}
