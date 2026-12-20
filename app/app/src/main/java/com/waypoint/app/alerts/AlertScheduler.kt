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
    const val ACTION_READY = "com.waypoint.app.GET_READY"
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

    private fun reg(c: Context) = c.getSharedPreferences("alert_registry", Context.MODE_PRIVATE)

    /** Every event id that has (or had) an alarm registered; removed only after its alarms are cancelled. */
    fun registered(c: Context): Set<String> = reg(c).all.keys

    /** One-time reset: API 34+ cancelAll() clears only THIS app's alarms (orphans from before the registry); the refresh worker then re-arms from the store and the live plan. */
    fun resetOnce(c: Context) {
        val meta = c.getSharedPreferences("alert_registry_meta", Context.MODE_PRIVATE)
        val state = object : CleanupState {
            override fun epochDone() = meta.getInt("cleanup_epoch", 0)
            override fun pending() = meta.getBoolean("cleanup_pending", false)
            override fun setPending(v: Boolean) = meta.edit().putBoolean("cleanup_pending", v).commit()
            override fun setEpochDone(e: Int) = meta.edit().putInt("cleanup_epoch", e).commit()
        }
        LegacyAlarmCleanup.run(
            state, Build.VERSION.SDK_INT,
            {
                // cancelAll() exists only on API 34+; LegacyAlarmCleanup already refuses older levels.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancelAll()
                }
            },
            {
                val now = System.currentTimeMillis()
                for (id in LeaveAlertStore.ids(c)) LeaveAlertStore.get(c, id)?.let {
                    rearmEntry(c, it, now)
                }
            },
        )
    }

    /**
     * An interrupted epoch cleanup leaves its pending marker set. On the next process start, ask the
     * refresh worker to run now: it repeats the cleanup (API 34+) and re-arms every stored alert.
     * Android cannot guarantee when that worker runs, and a process that never restarts is not helped.
     */
    fun rearmEntry(c: Context, a: StoredAlert, now: Long) {
        for (arm in AlertPolicy.rearmPlan(a, now)) when (arm.kind) {
            AlarmKind.LEAVE -> scheduleLeave(c, arm.eventId, arm.atMs)
            AlarmKind.RECHECK -> scheduleRecheck(c, arm.eventId, arm.atMs)
            AlarmKind.READY -> scheduleReady(c, arm.eventId, arm.atMs)
        }
    }

    fun recoverIfInterrupted(c: Context) {
        val meta = c.getSharedPreferences("alert_registry_meta", Context.MODE_PRIVATE)
        AlertPolicy.recoverIfInterrupted(meta.getBoolean("cleanup_pending", false)) { RefreshWorker.runNow(c) }
    }

    fun scheduleLeave(c: Context, eventId: String, atMs: Long) {
        reg(c).edit().putString(eventId, "1").commit()
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val p = pi(c, ACTION_LEAVE, eventId)
        if (exactAllowed(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, p)
    }

    fun scheduleReady(c: Context, eventId: String, atMs: Long) {
        reg(c).edit().putString(eventId, "1").commit()
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val p = pi(c, ACTION_READY, eventId)
        if (exactAllowed(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, p)
    }

    /** Inexact wake-up shortly before the alert to refresh traffic. */
    fun scheduleRecheck(c: Context, eventId: String, atMs: Long) {
        reg(c).edit().putString(eventId, "1").commit()
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi(c, ACTION_RECHECK, eventId))
    }

    fun cancelAll(c: Context) { for (id in (LeaveAlertStore.ids(c) + registered(c)).toList()) cancel(c, id) }

    fun cancel(c: Context, eventId: String) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pi(c, ACTION_LEAVE, eventId)); am.cancel(pi(c, ACTION_RECHECK, eventId)); am.cancel(pi(c, ACTION_READY, eventId))
        androidx.core.app.NotificationManagerCompat.from(c).cancel(("ready"+eventId).hashCode())
        androidx.core.app.NotificationManagerCompat.from(c).cancel(eventId.hashCode())
        LeaveAlertStore.remove(c, eventId)
        reg(c).edit().remove(eventId).commit()
    }
}
