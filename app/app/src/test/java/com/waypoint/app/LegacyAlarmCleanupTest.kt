package com.waypoint.app

import com.waypoint.app.alerts.CleanupState
import com.waypoint.app.alerts.LegacyAlarmCleanup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyAlarmCleanupTest {
    private class S(var e: Int = 0, var p: Boolean = false,
                    var failPending: Boolean = false, var failEpoch: Boolean = false) : CleanupState {
        override fun epochDone() = e
        override fun pending() = p
        override fun setPending(v: Boolean): Boolean { if (failPending) return false; p = v; return true }
        override fun setEpochDone(e: Int): Boolean { if (failEpoch) return false; this.e = e; return true }
    }

    private val ep = LegacyAlarmCleanup.EPOCH

    @Test fun cancelsThenRearmsThenMarksDone() {
        val s = S(); val log = ArrayList<String>()
        assertTrue(LegacyAlarmCleanup.run(s, 35, { log += "cancel" }, { log += "rearm" }))
        assertEquals(listOf("cancel", "rearm"), log)
        assertEquals(ep, s.e); assertFalse(s.p)
    }

    @Test fun doesNothingOnceDone() {
        val s = S(ep); var calls = 0
        assertTrue(LegacyAlarmCleanup.run(s, 35, { calls++ }, { calls++ }))
        assertEquals(0, calls)
    }

    @Test fun belowApi34IsUnsupportedAndTouchesNothing() {
        val s = S(); var calls = 0
        assertFalse(LegacyAlarmCleanup.run(s, 33, { calls++ }, { calls++ }))
        assertEquals(0, calls); assertEquals(0, s.e); assertFalse(s.p)
    }

    @Test fun crashAfterCancelKeepsPendingAndRetryRearms() {
        val s = S(); var rearmed = 0
        assertFalse(LegacyAlarmCleanup.run(s, 35, {}, { throw IllegalStateException("died") }))
        assertTrue(s.p); assertEquals(0, s.e)
        assertTrue(LegacyAlarmCleanup.run(s, 35, {}, { rearmed++ }))
        assertEquals(1, rearmed); assertEquals(ep, s.e); assertFalse(s.p)
    }

    @Test fun cancelFailureKeepsPendingAndRetries() {
        val s = S()
        assertFalse(LegacyAlarmCleanup.run(s, 35, { throw SecurityException("x") }, {}))
        assertTrue(s.p)
        assertTrue(LegacyAlarmCleanup.run(s, 35, {}, {}))
        assertFalse(s.p)
    }

    @Test fun pendingFromOlderEpochStillRepeats() {
        val s = S(ep, true); var n = 0
        assertTrue(LegacyAlarmCleanup.run(s, 35, { n++ }, { n++ }))
        assertEquals(2, n); assertFalse(s.p)
    }

    @Test fun olderEpochRunsAgain() {
        val s = S(1); var n = 0
        assertTrue(LegacyAlarmCleanup.run(s, 35, { n++ }, { n++ }))
        assertEquals(2, n); assertEquals(ep, s.e)
    }

    @Test fun pendingCommitFailureAbortsBeforeCancel() {
        val s = S(failPending = true); var calls = 0
        assertFalse(LegacyAlarmCleanup.run(s, 35, { calls++ }, { calls++ }))
        assertEquals(0, calls); assertEquals(0, s.e)
    }

    @Test fun completionCommitFailureKeepsPendingAndRetries() {
        val s = S(failEpoch = true); var n = 0
        assertFalse(LegacyAlarmCleanup.run(s, 35, { n++ }, { n++ }))
        assertTrue(s.p); assertEquals(0, s.e)
        s.failEpoch = false
        assertTrue(LegacyAlarmCleanup.run(s, 35, { n++ }, { n++ }))
        assertEquals(4, n); assertEquals(ep, s.e); assertFalse(s.p)
    }
}
