package com.waypoint.app.ui.screens.home

import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.DispatchPlanDto
import com.waypoint.app.data.model.RouteSummaryDto
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LaterSelectionTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private val now = ZonedDateTime.of(2026, 10, 27, 10, 0, 0, 0, ist)
    private val nowMs = now.toInstant().toEpochMilli()

    private fun ev(id: String, at: ZonedDateTime, lat: Double? = 18.5, lng: Double? = 73.8, allDay: Boolean = false) =
        CalendarEventDto(id, id, at.toOffsetDateTime().toString(), at.plusHours(1).toOffsetDateTime().toString(), null, lat, lng, isAllDay = allDay)

    @Test fun allDayEventsAreNeverPlanned() {
        // All-day events render at 05:30 IST (UTC midnight) and must never be picked for a leave plan.
        val allDay = ev("ad", now.withHour(5).withMinute(30), allDay = true)
        val timed = ev("t", now.plusHours(1))
        assertEquals("t", LaterSelection.next(listOf(allDay, timed), nowMs)?.id)
        assertEquals(listOf("t"), LaterSelection.later(listOf(allDay, timed), null, nowMs, ist).map { it.id })
        // An all-day event alone means no next event and no later plans.
        assertEquals(null, LaterSelection.next(listOf(allDay), nowMs))
        assertEquals(emptyList<String>(), LaterSelection.later(listOf(allDay), null, nowMs, ist).map { it.id })
    }

    @Test fun sameLocalDayOnly_usesTheLocalZoneNotUtc() {
        // 23:30 IST today is 18:00 UTC today; 00:30 IST tomorrow is 19:00 UTC today, the same UTC day but a different local day.
        val lateToday = ev("a", now.withHour(23).withMinute(30))
        val tomorrowLocal = ev("b", now.plusDays(1).withHour(0).withMinute(30))
        assertEquals(listOf("a"), LaterSelection.later(listOf(lateToday, tomorrowLocal), null, nowMs, ist).map { it.id })
    }

    @Test fun excludesPastStartedFirstUnlocatedAndHalfLocatedAndDuplicates() {
        val past = ev("past", now.minusHours(1))
        val first = ev("first", now.plusHours(1))
        val noPlace = ev("np", now.plusHours(2), null, null)
        val half = ev("half", now.plusHours(2), 18.5, null)
        val ok = ev("ok", now.plusHours(3))
        val dup = ev("ok", now.plusHours(4))
        assertEquals(listOf("ok"), LaterSelection.later(listOf(past, first, noPlace, half, ok, dup), "first", nowMs, ist).map { it.id })
    }

    @Test fun noCap() {
        val many = (1..9).map { ev("e$it", now.plusMinutes(10L * it)) }
        assertEquals(9, LaterSelection.later(many, null, nowMs, ist).size)
    }

    @Test fun firstEventWithoutPlaceKeepsLaterOnes() {
        val first = ev("first", now.plusMinutes(30), null, null)
        val later = ev("later", now.plusHours(2))
        assertEquals("first", LaterSelection.next(listOf(first, later), nowMs)?.id)
        assertEquals(listOf("later"), LaterSelection.later(listOf(first, later), null, nowMs, ist).map { it.id })
    }

    @Test fun aLeaveTimeTooFarOutIsRecheckedWhenItEntersTheWindow() {
        // An event 5 hours out: the wait is exactly the distance to the 3-hour window edge.
        val start = nowMs + java.time.Duration.ofHours(5).toMillis()
        assertEquals(java.time.Duration.ofHours(2).toMillis(), LaterSelection.recheckDelayMs(start, nowMs))
    }

    @Test fun anEventAlreadyInsideTheWindowIsFetchedNowNotLater() {
        assertNull(LaterSelection.recheckDelayMs(nowMs + java.time.Duration.ofMinutes(30).toMillis(), nowMs))
    }

    @Test fun aWakeIsNotHeldForAnEventTooFarOutToBother() {
        assertNull(LaterSelection.recheckDelayMs(nowMs + java.time.Duration.ofHours(11).toMillis(), nowMs))
    }

    @Test fun planWorthFetchingOnlyInsideTheThreeHourWindow() {
        assertTrue(LaterSelection.planWorthFetching(now.plusMinutes(30).toInstant().toEpochMilli(), nowMs))
        assertTrue(LaterSelection.planWorthFetching(now.plusHours(3).toInstant().toEpochMilli(), nowMs))
        assertFalse(LaterSelection.planWorthFetching(now.plusHours(3).plusMinutes(1).toInstant().toEpochMilli(), nowMs))
        assertFalse(LaterSelection.planWorthFetching(now.plusDays(1).toInstant().toEpochMilli(), nowMs))
    }

    @Test fun nextSkipsStartedEvents() {
        assertEquals("b", LaterSelection.next(listOf(ev("a", now.minusMinutes(5)), ev("b", now.plusMinutes(5))), nowMs)?.id)
        assertNull(LaterSelection.next(listOf(ev("a", now.minusMinutes(5))), nowMs))
    }

    private fun plan(id: String) = DispatchPlanDto(
        id, id, now.toOffsetDateTime().toString(), "home", 5, "general", now.toOffsetDateTime().toString(), "upcoming",
        RouteSummaryDto(null, "Usual", 1, 1, 1, 0, false), null, "m", now.toOffsetDateTime().toString(),
    )

    @Test fun pillPrefersFirstThenFirstLiveLater() {
        val p1 = plan("p1"); val p2 = plan("p2")
        val laterList = listOf(
            LaterPlan("x", "x", LeavePlanState.Unavailable("x", "r")),
            LaterPlan("y", "y", LeavePlanState.Live(p2)),
        )
        assertSame(p1, LaterSelection.pillPlan(LeavePlanState.Live(p1), laterList))
        assertSame(p2, LaterSelection.pillPlan(LeavePlanState.NeedsLocation("t"), laterList))
        assertNull(LaterSelection.pillPlan(LeavePlanState.Loading, emptyList()))
    }

    @Test fun skipped_event_is_not_next() {
        val first = ev("first", now.plusMinutes(30))
        val second = ev("second", now.plusHours(1))
        assertEquals("second", LaterSelection.next(listOf(first, second), nowMs, setOf("first"))?.id)
    }

    @Test fun skipping_everything_leaves_no_next() {
        val first = ev("first", now.plusMinutes(30))
        assertNull(LaterSelection.next(listOf(first), nowMs, setOf("first")))
    }

    @Test fun skipped_event_is_not_in_later() {
        val first = ev("first", now.plusMinutes(30))
        val second = ev("second", now.plusHours(1))
        val third = ev("third", now.plusHours(2))
        assertEquals(
            listOf("third"),
            LaterSelection.later(listOf(first, second, third), "first", nowMs, ist, setOf("second")).map { it.id },
        )
    }
}
