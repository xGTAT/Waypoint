package com.waypoint.app.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Debug builds only. Schedules a labelled synthetic alert so notification delivery can be tested without a traffic call. */
class DebugAlertTrigger : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val secs = i.getIntExtra("secs", 60)
        // dest=true attaches a synthetic Pune destination so the Maps action can be checked.
        val withDest = i.getBooleanExtra("dest", false)
        val now = System.currentTimeMillis()
        val at = now + secs * 1000L
        LeaveAlertStore.put(c, StoredAlert("wp-debug-test", "[WP-TEST] Synthetic alert", at, at + 20 * 60000L, now, 10, 20, 0, 0, null, "Test origin", if (withDest) 18.4636 else null, if (withDest) 73.8670 else null))
        AlertScheduler.scheduleLeave(c, "wp-debug-test", at)
    }
}
