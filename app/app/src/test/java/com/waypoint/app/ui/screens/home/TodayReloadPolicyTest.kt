package com.waypoint.app.ui.screens.home

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayReloadPolicyTest {
    private val today = LocalDate.of(2026, 11, 8)

    @Test fun switchingToWeekAndBackDoesNotReload() {
        repeat(10) { assertFalse(todayNeedsReload(today, today, 2, 2)) }
    }

    @Test fun switchingToPlacesAndBackDoesNotReload() {
        assertFalse(todayNeedsReload(today, today, 0, 0))
    }

    @Test fun editOnAnotherTabReloads() {
        assertTrue(todayNeedsReload(today, today, 2, 3))
    }

    @Test fun nextDayReloadsEvenWithoutAnEdit() {
        assertTrue(todayNeedsReload(today, today.plusDays(1), 2, 2))
    }

    @Test fun missingLoadStampIsNotTreatedAsFresh() {
        assertTrue(todayNeedsReload(null, today, null, 0))
    }
}
