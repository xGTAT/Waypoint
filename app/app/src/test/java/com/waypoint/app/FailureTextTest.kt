package com.waypoint.app

import com.waypoint.app.data.FailureText
import com.waypoint.app.ui.screens.places.DELETE_FAILED
import com.waypoint.app.ui.screens.places.DELETE_IN_USE
import com.waypoint.app.ui.screens.places.deleteFailureFor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/** Synthetic HTTP failures built in memory. No server, no token, no network. */
class FailureTextTest {
    private fun http(code: Int, body: String = "") =
        HttpException(Response.error<Any>(code, body.toResponseBody("application/json".toMediaType())))

    @Test fun http_500_says_retry_and_does_not_ask_to_reconnect() {
        val f = FailureText.from(http(500))
        assertEquals("Something went wrong on our side. Tap Retry to try again.", f.message)
        assertFalse(f.needsReconnect)
    }

    @Test fun network_failure_is_a_different_message_from_http_500() {
        val net = FailureText.from(IOException("boom"))
        assertEquals("Can't reach Waypoint right now. Check your connection and try again.", net.message)
        assertFalse(net.message == FailureText.from(http(500)).message)
    }

    @Test fun http_409_token_unreadable_asks_to_reconnect() {
        val f = FailureText.from(http(409, "{\"detail\":\"token_unreadable\"}"))
        assertTrue(f.needsReconnect)
    }

    @Test fun http_409_not_connected_asks_to_reconnect_with_calendar_permission() {
        val f = FailureText.from(http(409, "{\"detail\":\"not_connected\"}"))
        assertTrue(f.needsReconnect); assertTrue(f.message.contains("Calendar"))
    }

    @Test fun http_401_asks_to_sign_in_again() {
        assertTrue(FailureText.from(http(401)).needsReconnect)
    }

    @Test fun place_delete_409_is_in_use_and_other_failures_are_generic() {
        assertEquals(DELETE_IN_USE, deleteFailureFor(http(409)))
        assertEquals(DELETE_FAILED, deleteFailureFor(http(500)))
        assertEquals(DELETE_FAILED, deleteFailureFor(IOException("x")))
    }
}
