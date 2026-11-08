package com.waypoint.app.alerts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipPolicyTest {
    @Test fun future_event_stays_skipped() =
        assertEquals(setOf("e1"), SkipPolicy.activeIds(mapOf("e1" to 2_000_000L), 1_000_000L))

    @Test fun started_event_skip_expires() =
        assertTrue(SkipPolicy.activeIds(mapOf("e1" to 1_000_000L), 1_000_000L).isEmpty())

    @Test fun only_expired_entries_drop() =
        assertEquals(
            setOf("b"),
            SkipPolicy.activeIds(mapOf("a" to 500_000L, "b" to 5_000_000L), 1_000_000L),
        )
}
