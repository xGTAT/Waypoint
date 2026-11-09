package com.waypoint.app

import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.ui.screens.home.LastLocation
import com.waypoint.app.ui.screens.home.LastLocationSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastLocationSelectionTest {
    private fun ev(id: String, start: String, lat: Double? = null, lng: Double? = null, end: String = start) =
        CalendarEventDto(id, id, "2026-11-09T${start}:00+05:30", "2026-11-09T${end}:00+05:30", lat = lat, lng = lng)

    @Test fun device_fix_wins_when_start_from_location_on() {
        val fix = LastLocation(18.52, 73.85, 123L)
        val out = LastLocationSelection.pick(listOf(ev("a", "09:00", 18.5, 73.8)), true, fix)
        assertEquals(fix, out)
    }

    @Test fun falls_back_to_last_located_event_when_toggle_off() {
        val out = LastLocationSelection.pick(listOf(ev("a", "09:00", 18.5, 73.8, end = "10:30"), ev("b", "11:00")), false, null)
        assertEquals(18.5, out!!.lat, 1e-9)
        assertEquals(java.time.OffsetDateTime.parse("2026-11-09T10:30:00+05:30").toInstant().toEpochMilli(), out.seenAtMs)
    }

    @Test fun toggle_off_ignores_the_fix() {
        val out = LastLocationSelection.pick(listOf(ev("a", "09:00", 18.5, 73.8)), false, LastLocation(18.9, 73.9, 5L))
        assertEquals(18.5, out!!.lat, 1e-9)
    }

    @Test fun null_when_nothing_to_show() {
        assertNull(LastLocationSelection.pick(emptyList(), false, null))
        assertNull(LastLocationSelection.pick(listOf(ev("a", "09:00")), false, null))
    }

    @Test fun placeholder_zero_zero_is_not_a_place() {
        assertNull(LastLocationSelection.pick(listOf(ev("a", "09:00", 0.0, 0.0)), false, null))
    }
}
