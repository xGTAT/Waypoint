package com.waypoint.app

import com.waypoint.app.alerts.OriginPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class OriginPolicyTest {
    @Test fun turning_off_with_permission_turns_off() =
        assertEquals(OriginPolicy.ToggleAction.TURN_OFF, OriginPolicy.onToggle(wantOn = false, permissionGranted = true))
    @Test fun turning_off_without_permission_never_asks() =
        assertEquals(OriginPolicy.ToggleAction.TURN_OFF, OriginPolicy.onToggle(wantOn = false, permissionGranted = false))
    @Test fun turning_on_with_permission_turns_on() =
        assertEquals(OriginPolicy.ToggleAction.TURN_ON, OriginPolicy.onToggle(wantOn = true, permissionGranted = true))
    @Test fun turning_on_without_permission_asks_first() =
        assertEquals(OriginPolicy.ToggleAction.ASK_PERMISSION, OriginPolicy.onToggle(wantOn = true, permissionGranted = false))
    @Test fun origin_follows_the_toggle() {
        assertEquals("auto", OriginPolicy.origin(true))
        assertEquals("home", OriginPolicy.origin(false))
    }
}
