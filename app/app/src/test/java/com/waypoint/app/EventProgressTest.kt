package com.waypoint.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import com.waypoint.app.ui.design.eventProgress

class EventProgressTest {
    private val zone = ZoneId.systemDefault()

    private fun iso(h: Int, m: Int): String =
        java.time.LocalDate.now().atTime(h, m).atZone(zone).toOffsetDateTime().toString()

    private fun at(h: Int, m: Int): ZonedDateTime = java.time.LocalDate.now().atTime(h, m).atZone(zone)

    @Test fun `halfway through the event fills half the line`() {
        assertEquals(0.5f, eventProgress(iso(12, 0), iso(13, 0), at(12, 30)), 0.001f)
    }

    @Test fun `before the event the line stays empty`() {
        assertEquals(0f, eventProgress(iso(12, 0), iso(13, 0), at(11, 0)), 0.001f)
    }

    @Test fun `after the event the line stays empty`() {
        assertEquals(0f, eventProgress(iso(12, 0), iso(13, 0), at(14, 0)), 0.001f)
    }

    @Test fun `unparseable input stays empty`() {
        assertEquals(0f, eventProgress("junk", "junk", at(12, 0)), 0.001f)
    }
}
