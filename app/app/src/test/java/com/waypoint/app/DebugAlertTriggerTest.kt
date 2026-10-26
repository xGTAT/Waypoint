package com.waypoint.app

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import com.waypoint.app.alerts.DebugAlertTrigger
import com.waypoint.app.alerts.LeaveAlertStore
import com.waypoint.app.alerts.Notifier
import com.waypoint.app.alerts.StoredAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Synthetic data only. The clear action must remove the test alert and leave other entries alone. */
@RunWith(RobolectricTestRunner::class)
class DebugAlertTriggerTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val posted get() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications

    private fun alert(id: String) = StoredAlert(id, "Synthetic $id", 1000L, 2_000_000L, 1000L, 10, 20, 0, 0, null, "origin")

    @Test @Config(application = Application::class, sdk = [32]) fun clear_removes_only_the_test_alert() {
        LeaveAlertStore.put(app, alert("other-synthetic"))
        val send = Intent(DebugAlertTrigger.ACTION_CLEAR)
        DebugAlertTrigger().onReceive(app, Intent("com.waypoint.app.DEBUG_SCHEDULE_TEST").putExtra("secs", 30))
        assertNotNull(LeaveAlertStore.get(app, DebugAlertTrigger.TEST_ID))
        Notifier.leaveNow(app, alert(DebugAlertTrigger.TEST_ID), 1000L)
        Notifier.leaveNow(app, alert("other-synthetic"), 1000L)
        assertEquals(2, posted.size)

        DebugAlertTrigger().onReceive(app, send)

        assertNull(LeaveAlertStore.get(app, DebugAlertTrigger.TEST_ID))
        assertNotNull(LeaveAlertStore.get(app, "other-synthetic"))
        assertEquals(1, posted.size)
    }

    @Test @Config(application = Application::class, sdk = [32]) fun clear_when_nothing_scheduled_is_harmless() {
        DebugAlertTrigger().onReceive(app, Intent(DebugAlertTrigger.ACTION_CLEAR))
        assertNull(LeaveAlertStore.get(app, DebugAlertTrigger.TEST_ID))
    }

    @Test @Config(application = Application::class, sdk = [32]) fun clear_cancels_the_scheduled_alarm() {
        val am = shadowOf(app.getSystemService(AlarmManager::class.java))
        DebugAlertTrigger().onReceive(app, Intent("com.waypoint.app.DEBUG_SCHEDULE_TEST").putExtra("secs", 300))
        assertTrue("alarm was scheduled", am.scheduledAlarms.isNotEmpty())
        DebugAlertTrigger().onReceive(app, Intent(DebugAlertTrigger.ACTION_CLEAR))
        assertEquals(0, am.scheduledAlarms.size)
    }
}
