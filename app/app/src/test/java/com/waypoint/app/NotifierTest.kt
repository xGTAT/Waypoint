package com.waypoint.app

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import com.waypoint.app.alerts.AlertPolicy
import com.waypoint.app.alerts.Notifier
import com.waypoint.app.alerts.StoredAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Synthetic alerts only. Exercises the real Notifier against Robolectric's notification manager. */
@RunWith(RobolectricTestRunner::class)
class NotifierTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val posted get() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications

    private fun alert(lat: Double?, lng: Double?) =
        StoredAlert("n1", "Synthetic", 1000L, 2_000_000L, 1000L, 10, 20, 0, 0, null, "origin", lat, lng)

    @Test @Config(application = Application::class, sdk = [32]) fun leave_alert_is_posted_with_title() {
        Notifier.leaveNow(app, alert(null, null), 1000L)
        assertEquals(1, posted.size)
        assertEquals("Time to leave for Synthetic", posted[0].extras.getString(Notification.EXTRA_TITLE))
    }

    @Test @Config(application = Application::class, sdk = [32]) fun with_destination_has_snooze_and_open_in_maps_actions() {
        Notifier.leaveNow(app, alert(18.5, 73.8), 1000L)
        val n = posted.single()
        assertEquals(listOf("I've left", "Snooze 5 min", "Open in Maps"), n.actions.map { it.title.toString() })
        val intent: Intent = shadowOf(n.actions[2].actionIntent).savedIntent
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(AlertPolicy.mapsUrl(18.5, 73.8), intent.data.toString())
    }

    @Test @Config(application = Application::class, sdk = [32]) fun without_destination_has_snooze_only() {
        Notifier.leaveNow(app, alert(null, null), 1000L)
        assertEquals(listOf("I've left", "Snooze 5 min"), posted.single().actions.map { it.title.toString() })
    }

    @Test @Config(application = Application::class, sdk = [32]) fun content_tap_opens_the_app() {
        Notifier.leaveNow(app, alert(null, null), 1000L)
        assertNotNull(posted.single().contentIntent)
        assertEquals(true, shadowOf(posted.single().contentIntent as PendingIntent).isActivityIntent)
    }

    @Test @Config(application = Application::class, sdk = [34]) fun no_notification_without_permission_on_api_34() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notifier.leaveNow(app, alert(18.5, 73.8), 1000L)
        assertEquals(0, posted.size)
    }

    @Test @Config(application = Application::class, sdk = [34]) fun notification_posts_when_permission_granted_on_api_34() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notifier.leaveNow(app, alert(18.5, 73.8), 1000L)
        assertEquals(1, posted.size)
    }
}