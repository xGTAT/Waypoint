package com.waypoint.app.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class EventTextParserTest {
    private val today = LocalDate.of(2026, 10, 28)  // a Wednesday

    @Test fun `title is the first non-empty line`() {
        val p = EventTextParser.parse("DBMS viva at 3pm tomorrow", today)
        assertEquals("DBMS viva at 3pm tomorrow", p.title)
    }

    @Test fun `tomorrow resolves to the next day`() {
        val p = EventTextParser.parse("Viva tomorrow at 3pm", today)
        assertEquals(today.plusDays(1), p.day)
        assertEquals(15 * 60, p.startMin)
        assertEquals(16 * 60, p.endMin)
    }

    @Test fun `weekday name resolves to its next occurrence`() {
        val p = EventTextParser.parse("Gym on Friday 6pm", today)
        assertEquals(LocalDate.of(2026, 10, 30), p.day)
        assertEquals(18 * 60, p.startMin)
    }

    @Test fun `date with month name`() {
        val p = EventTextParser.parse("Fest on 5 November 10:00", today)
        assertEquals(LocalDate.of(2026, 11, 5), p.day)
        assertEquals(10 * 60, p.startMin)
    }

    @Test fun `numeric date`() {
        val p = EventTextParser.parse("Meet 12/11 at 9.30", today)
        assertEquals(LocalDate.of(2026, 11, 12), p.day)
        assertEquals(9 * 60 + 30, p.startMin)
    }

    @Test fun `two times give start and end`() {
        val p = EventTextParser.parse("Workshop today 2pm to 4pm", today)
        assertEquals(14 * 60, p.startMin)
        assertEquals(16 * 60, p.endMin)
    }

    @Test fun `no time leaves start empty and defaults day to today`() {
        val p = EventTextParser.parse("Call mom", today)
        assertEquals(today, p.day)
        assertNull(p.startMin)
    }

    @Test fun `place text after at`() {
        val p = EventTextParser.parse("DS lab tomorrow 10:00 at College", today)
        assertEquals("college", p.placeText)
    }

    @Test fun `24 hour clock`() {
        val p = EventTextParser.parse("Standup 17:45 today", today)
        assertEquals(17 * 60 + 45, p.startMin)
    }
}
