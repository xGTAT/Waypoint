package com.waypoint.app

import com.waypoint.app.data.FailureText
import com.waypoint.app.data.repository.SignOutFailed
import com.waypoint.app.data.repository.SignOutResult
import com.waypoint.app.data.repository.TokenSaveOutcome
import com.waypoint.app.data.repository.saveTokenTracked
import com.waypoint.app.data.repository.signOutSafely
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.ConnectException
import java.net.UnknownHostException

/** Plain JVM tests (no Robolectric, no Android classes): sign-out, token save and error wording. */
class RecoveryLogicTest {
    private fun http(code: Int, body: String) =
        HttpException(Response.error<Any>(code, body.toResponseBody("application/json".toMediaType())))

    @Test fun signOut_offline_dns_failure_still_clears_local_session() = runBlocking {
        var session = true
        val r = signOutSafely(
            remote = { throw UnknownHostException("sjkl.supabase.co") },
            clearLocal = { session = false },
            isCleared = { !session },
        )
        assertTrue(r is SignOutResult.LocalOnly)
        assertEquals("UnknownHostException", (r as SignOutResult.LocalOnly).reason)
        assertFalse(session)
    }
    @Test fun signOut_online_reports_remote_revoked() = runBlocking {
        var session = true
        val r = signOutSafely({ session = false }, { error("not needed") }, { !session })
        assertEquals(SignOutResult.RemoteRevoked, r)
    }
    @Test fun signOut_does_not_claim_success_if_local_clear_fails() {
        val e = runCatching { runBlocking { signOutSafely({ throw UnknownHostException("x") }, { error("disk") }, { false }) } }.exceptionOrNull()
        assertTrue(e is SignOutFailed)
    }
    @Test fun signOut_does_not_claim_success_if_session_still_present() {
        val e = runCatching { runBlocking { signOutSafely({ throw ConnectException("x") }, { }, { false }) } }.exceptionOrNull()
        assertTrue(e is SignOutFailed)
    }
    @Test fun signOut_remote_ok_but_session_lingers_is_cleared_locally_and_labelled() = runBlocking {
        var session = true
        val r = signOutSafely({ }, { session = false }, { !session })
        assertTrue(r is SignOutResult.LocalOnly)
    }

    @Test fun tokenSave_success_clears_pending() = runBlocking {
        val flags = mutableListOf<Boolean>()
        var sent: String? = null
        val o = saveTokenTracked("rt", retryable = true, send = { sent = it }, setPending = { flags += it })
        assertEquals(TokenSaveOutcome.Saved, o); assertEquals("rt", sent); assertEquals(false, flags.last())
    }
    @Test fun tokenSave_failure_propagates_and_stays_pending_for_a_resendable_token() {
        val flags = mutableListOf<Boolean>()
        val e = runCatching { runBlocking { saveTokenTracked("rt", retryable = true, send = { throw http(500, "{}") }, setPending = { flags += it }) } }.exceptionOrNull()
        assertTrue(e is HttpException); assertEquals(true, flags.last())
    }
    @Test fun tokenSave_missing_token_is_reported_not_silent() = runBlocking {
        val flags = mutableListOf<Boolean>()
        assertEquals(TokenSaveOutcome.NoToken, saveTokenTracked(null, retryable = true, send = { fail() }, setPending = { flags += it }))
        // Nothing was sent and there is nothing to resend, so no Sync retry is promised.
        assertEquals(false, flags.last())
    }

    @Test fun wrong_key_409_asks_for_reconnect() {
        val f = FailureText.from(http(409, """{"detail":{"code":"token_unreadable","message":"x"}}"""))
        assertTrue(f.needsReconnect); assertTrue(f.message.contains("sign in again"))
        assertFalse(f.message.contains("InvalidTag"))
    }
    @Test fun not_connected_409_asks_for_reconnect() = assertTrue(FailureText.from(http(409, """{"detail":{"code":"not_connected"}}""")).needsReconnect)
    @Test fun expired_session_401_asks_for_reconnect() = assertTrue(FailureText.from(http(401, "{}")).needsReconnect)
    @Test fun server_500_is_not_a_reconnect_and_says_retry() {
        val f = FailureText.from(http(500, "{}")); assertFalse(f.needsReconnect); assertTrue(f.message.contains("Retry"))
    }
    @Test fun network_failures_say_server_unreachable_and_never_reconnect() {
        for (e in listOf(ConnectException("Failed to connect to /100.66.109.19:8000"), UnknownHostException("h"), java.net.SocketTimeoutException("t"))) {
            val f = FailureText.from(e)
            assertFalse(f.needsReconnect); assertTrue(f.message.contains("Check your connection")); assertTrue(f.message.contains("try again", ignoreCase = true))
        }
    }
}
