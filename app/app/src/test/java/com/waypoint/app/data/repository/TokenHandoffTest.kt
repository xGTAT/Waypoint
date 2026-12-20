package com.waypoint.app.data.repository

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/**
 * The Google hand-off: a spent one-time code is never resent, and a failed hand-off never
 * stops the calendar sync that follows it.
 */
class TokenHandoffTest {

    @Test
    fun a_spent_server_auth_code_is_dropped_instead_of_being_retried() = runTest {
        var pending = false
        var sends = 0
        try {
            saveTokenTracked(
                token = "server-auth-code",
                retryable = false,
                send = { sends++; throw IOException("502 from the token exchange") },
                setPending = { pending = it },
            )
            fail("the failure must reach the caller")
        } catch (e: IOException) {
            // expected
        }
        assertEquals(1, sends)
        assertFalse("a single-use code must not stay queued for another Sync", pending)
    }

    @Test
    fun a_refresh_token_stays_pending_so_a_sync_can_send_it_again() = runTest {
        var pending = false
        try {
            saveTokenTracked(
                token = "provider-refresh-token",
                retryable = true,
                send = { throw IOException("offline") },
                setPending = { pending = it },
            )
            fail("the failure must reach the caller")
        } catch (e: IOException) {
            // expected
        }
        assertTrue("a refresh token can be re-sent, so a retry is still worth offering", pending)
    }

    @Test
    fun a_successful_save_clears_the_pending_flag() = runTest {
        var pending = true
        val outcome = saveTokenTracked("code", retryable = false, send = { }, setPending = { pending = it })
        assertEquals(TokenSaveOutcome.Saved, outcome)
        assertFalse(pending)
    }

    @Test
    fun a_session_with_no_google_token_has_nothing_to_retry() = runTest {
        var pending = true
        var sends = 0
        val outcome = saveTokenTracked(null, retryable = true, send = { sends++ }, setPending = { pending = it })
        assertEquals(TokenSaveOutcome.NoToken, outcome)
        assertEquals(0, sends)
        assertFalse("retrying with no token can never succeed", pending)
    }

    @Test
    fun the_sync_still_runs_when_the_hand_off_fails() = runTest {
        var synced = false
        val failure = syncAfterHandoff(
            pendingTokenSave = true,
            saveToken = { throw IOException("502 from the token exchange") },
            sync = { synced = true },
        )
        assertTrue("the sync is what reports the real calendar state, so it must still run", synced)
        assertNotNull("the hand-off failure is reported on its own", failure)
    }

    @Test
    fun nothing_is_sent_when_no_hand_off_is_pending() = runTest {
        var sent = false
        var synced = false
        val failure = syncAfterHandoff(false, saveToken = { sent = true }, sync = { synced = true })
        assertFalse(sent)
        assertTrue(synced)
        assertNull(failure)
    }

    @Test
    fun a_successful_hand_off_reports_no_failure() = runTest {
        var sent = false
        var synced = false
        val failure = syncAfterHandoff(true, saveToken = { sent = true }, sync = { synced = true })
        assertTrue(sent)
        assertTrue(synced)
        assertNull(failure)
    }
}
