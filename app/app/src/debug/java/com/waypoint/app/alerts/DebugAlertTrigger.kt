package com.waypoint.app.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat

/** Debug builds only. Schedules or clears one labelled synthetic alert so notification delivery can be tested without a traffic call. */
class DebugAlertTrigger : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == ACTION_CLEAR) { clearTestAlert(c); return }
        val secs = boundedSecs(i.getIntExtra("secs", 60))
        // dest=true attaches a synthetic Pune destination so the Maps action can be checked.
        val withDest = i.getBooleanExtra("dest", false)
        val now = System.currentTimeMillis()
        val at = now + secs * 1000L
        LeaveAlertStore.put(c, StoredAlert(TEST_ID, "[WP-TEST] Synthetic alert", at, at + 20 * 60000L, now, 10, 20, 0, 0, null, "Test origin", if (withDest) 18.4636 else null, if (withDest) 73.8670 else null))
        AlertScheduler.scheduleLeave(c, TEST_ID, at)
    }

    companion object {
        const val TEST_ID = "wp-debug-test"
        const val ACTION_CLEAR = "com.waypoint.app.DEBUG_CLEAR_TEST"
        const val MIN_SECS = 5
        const val MAX_SECS = 1800

        /** The delay is clamped to 5 s .. 30 min, so a bad or hostile extra cannot schedule a far-off or immediate-loop alarm. */
        fun boundedSecs(raw: Int): Int = raw.coerceIn(MIN_SECS, MAX_SECS)

        /** Removes only the synthetic alert: its stored entry, registry entry, alarms and notification. Real entries are never touched. */
        fun clearTestAlert(c: Context) {
            AlertScheduler.cancel(c, TEST_ID)
            NotificationManagerCompat.from(c).cancel(TEST_ID.hashCode())
        }
    }
}
