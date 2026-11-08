package com.waypoint.app.alerts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FixAgeTest {
    private val now = 1_800_000_000_000L

    @Test fun freshFixSendsItsAgeInSeconds() {
        assertEquals(0L, FixAge.usableAgeSeconds(now, now))
        assertEquals(90L, FixAge.usableAgeSeconds(now, now - 90_500L))
    }

    @Test fun exactlyTenMinutesIsStillReportedAndOlderIsNot() {
        assertEquals(600L, FixAge.usableAgeSeconds(now, now - FixAge.MAX_MS))
        assertNull(FixAge.usableAgeSeconds(now, now - FixAge.MAX_MS - 1))
    }

    @Test fun aFixFromTheFutureCountsAsJustNow() {
        assertEquals(0L, FixAge.usableAgeSeconds(now, now + 5_000L))
    }
}
