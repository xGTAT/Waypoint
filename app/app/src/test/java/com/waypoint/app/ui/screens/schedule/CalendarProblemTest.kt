package com.waypoint.app.ui.screens.schedule

import org.junit.Assert.assertEquals
import org.junit.Test

/** A refused sync shows one of three situations, each with the one action that can help. */
class CalendarProblemTest {

    @Test
    fun a_missing_or_unshared_grant_asks_the_person_to_reconnect() {
        for (code in listOf("not_connected", "access_denied", "access_revoked")) {
            assertEquals(code, CalendarProblemAction.Reconnect, calendarProblem(code).action)
        }
    }

    @Test
    fun an_unreadable_stored_token_is_our_problem_and_offers_no_reconnect() {
        val p = calendarProblem("token_unreadable")
        assertEquals(CalendarProblemAction.OurSide, p.action)
        assertEquals(false, p.message.contains("Reconnect"))
    }

    @Test
    fun anything_else_is_just_worth_another_try() {
        assertEquals(CalendarProblemAction.Wait, calendarProblem(null).action)
        assertEquals(CalendarProblemAction.Wait, calendarProblem("something_new").action)
    }

    @Test
    fun the_screen_never_shows_a_raw_code() {
        for (code in listOf("not_connected", "access_denied", "access_revoked", "token_unreadable", null, "other")) {
            val p = calendarProblem(code)
            assertEquals(false, p.title.contains("_"))
            assertEquals(false, p.message.contains("_"))
            assertEquals(false, p.message.contains("code"))
        }
    }
}
