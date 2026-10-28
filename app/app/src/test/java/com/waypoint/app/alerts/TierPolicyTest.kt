package com.waypoint.app.alerts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TierPolicyTest {

    @Test
    fun intervalsFollowTheTiers() {
        assertEquals(TierPolicy.FAR_INTERVAL_MS, TierPolicy.refreshIntervalMs(181))
        assertEquals(TierPolicy.FAR_INTERVAL_MS, TierPolicy.refreshIntervalMs(600))
        assertEquals(TierPolicy.MID_INTERVAL_MS, TierPolicy.refreshIntervalMs(180))
        assertEquals(TierPolicy.MID_INTERVAL_MS, TierPolicy.refreshIntervalMs(61))
        assertEquals(0L, TierPolicy.refreshIntervalMs(60))
        assertEquals(0L, TierPolicy.refreshIntervalMs(0))
        assertEquals(0L, TierPolicy.refreshIntervalMs(-5))
    }

    @Test
    fun dueRespectsTheTierInterval() {
        val now = 1_000_000_000L
        // Inside the last hour: always due (the 15-min worker sets the cadence).
        assertTrue(TierPolicy.due(now - 60_000L, now, 30))
        // 1-3 h: due only after 30 min.
        assertFalse(TierPolicy.due(now - 29 * 60_000L, now, 120))
        assertTrue(TierPolicy.due(now - 30 * 60_000L, now, 120))
        // Beyond 3 h: due only after 60 min.
        assertFalse(TierPolicy.due(now - 59 * 60_000L, now, 300))
        assertTrue(TierPolicy.due(now - 60 * 60_000L, now, 300))
        // Never fetched before: due.
        assertTrue(TierPolicy.due(0L, now, 300))
    }

    @Test
    fun missingPermissionsListsWhatIsOff() {
        assertEquals(emptyList<String>(), AlertPolicy.missingPermissions(true, true))
        assertEquals(listOf("exact_alarms"), AlertPolicy.missingPermissions(false, true))
        assertEquals(listOf("notifications"), AlertPolicy.missingPermissions(true, false))
        assertEquals(listOf("exact_alarms", "notifications"), AlertPolicy.missingPermissions(false, false))
    }
}
