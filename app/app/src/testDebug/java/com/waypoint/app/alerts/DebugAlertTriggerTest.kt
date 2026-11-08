package com.waypoint.app.alerts

import org.junit.Assert.assertEquals
import org.junit.Test

class DebugAlertTriggerTest {
    @Test fun delayIsClamped() {
        assertEquals(5, DebugAlertTrigger.boundedSecs(Int.MIN_VALUE))
        assertEquals(5, DebugAlertTrigger.boundedSecs(-1))
        assertEquals(5, DebugAlertTrigger.boundedSecs(0))
        assertEquals(90, DebugAlertTrigger.boundedSecs(90))
        assertEquals(300, DebugAlertTrigger.boundedSecs(300))
        assertEquals(1800, DebugAlertTrigger.boundedSecs(1801))
        assertEquals(1800, DebugAlertTrigger.boundedSecs(Int.MAX_VALUE))
    }
}
