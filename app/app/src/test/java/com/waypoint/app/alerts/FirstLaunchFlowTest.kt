package com.waypoint.app.alerts
import org.junit.Assert.assertEquals
import org.junit.Test
class FirstLaunchFlowTest {
    @Test fun batteryComesFirst() { assertEquals("battery", firstLaunchStage(null, false, false, false)) }
    @Test fun completedNeverRepeatsEvenAfterPermissionRevoked() { assertEquals("done", firstLaunchStage("done", true, false, false)) }
    @Test fun batteryAlreadyGrantedSkipsToNotifications() { assertEquals("notifications", firstLaunchStage(null, false, true, false)) }
    @Test fun oldBatteryPromptIsNotRepeated() { assertEquals("notifications", firstLaunchStage(null, true, false, false)) }
    @Test fun processRestartAfterBatteryDialogAdvances() { assertEquals("notifications", firstLaunchStage("battery_wait", true, false, false)) }
    @Test fun grantedNotificationsSkipAsk() { assertEquals("done", firstLaunchStage("notifications", true, true, true)) }
    @Test fun bothGrantedSkipAllPrompts() { assertEquals("done", firstLaunchStage(null, false, true, true)) }
}
