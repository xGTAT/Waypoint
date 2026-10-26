package com.waypoint.app

import com.waypoint.app.alerts.StoredAlert
import com.waypoint.app.alerts.isDue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertDueTest {
    private fun alert(leaveAt: Long) =
        StoredAlert("e1", "t", leaveAt, leaveAt + 600_000L, leaveAt, 10, 20, 0, 0, null, "home")

    @Test fun alarm_at_the_stored_time_is_due() = assertTrue(alert(1_000_000L).isDue(1_000_000L))
    @Test fun alarm_a_few_seconds_early_is_due() = assertTrue(alert(1_000_000L).isDue(970_000L))
    @Test fun late_alarm_is_due() = assertTrue(alert(1_000_000L).isDue(1_300_000L))
    @Test fun stale_alarm_for_an_earlier_time_stays_silent() = assertFalse(alert(1_000_000L).isDue(400_000L))
}