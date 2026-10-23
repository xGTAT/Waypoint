package com.waypoint.app.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Schedules the "time to leave" alarm.
 *
 * Android 13+ does not pre-grant SCHEDULE_EXACT_ALARM, and the user can revoke it. When it is
 * missing we fall back to setAndAllowWhileIdle, which may fire late; the UI says so
 * (see [exactAllowed]). The alarm never fires before its trigger time.
 */
object AlertScheduler {
    const val EXTRA_EVENT_ID = "event_id"
    const val ACTION_LEAVE = "com.waypoint.app.LEAVE_ALERT"
    const val ACTION_RECHECK = "com.waypoint.app.RECHECK"

    fun exactAllowed(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    }

    private fun pi(c: Context, action: String, eventId: String): PendingIntent {
        val i = Intent(c, AlertReceiver::class.java).setAction(action).putExtra(EXTRA_EVENT_ID, eventId)
        return PendingIntent.getBroadcast(
            c, (action + eventId).hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun scheduleLeave(c: Context, eventId: String, atMs: Long) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val p = pi(c, ACTION_LEAVE, eventId)
        if (exactAllowed(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, p)
    }

    /** Inexact wake-up shortly before the alert to refresh traffic. */
    fun scheduleRecheck(c: Context, eventId: String, atMs: Long) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi(c, ACTION_RECHECK, eventId))
    }

    fun cancelAll(c: Context) { for (id in LeaveAlertStore.ids(c).toList()) cancel(c, id) }

    fun cancel(c: Context, eventId: String) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pi(c, ACTION_LEAVE, eventId)); am.cancel(pi(c, ACTION_RECHECK, eventId))
        LeaveAlertStore.remove(c, eventId)
    }
}
