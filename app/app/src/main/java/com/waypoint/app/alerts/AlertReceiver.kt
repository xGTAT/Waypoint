package com.waypoint.app.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlertReceiver : BroadcastReceiver() {
    companion object { const val ACTION_SNOOZE = "com.waypoint.app.alerts.SNOOZE" }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlertScheduler.ACTION_LEAVE -> {
                val id = intent.getStringExtra(AlertScheduler.EXTRA_EVENT_ID) ?: return
                    if (LeaveAlertStore.get(context, id) == null) { AlertScheduler.cancel(context, id); return }
                LeaveAlertStore.get(context, id)?.let {
                    // Skip if the event already started (e.g. moved or deleted since this alarm was set).
                    val now = System.currentTimeMillis()
                    when (AlertPolicy.onFire(it, now)) {
                        FireAction.NOTIFY -> Notifier.leaveNow(context, it)
                        // Early or stale alarm for a re-timed event: stay silent and re-arm the stored time.
                        FireAction.REARM -> AlertScheduler.scheduleLeave(context, id, it.leaveAtMs)
                        FireAction.SKIP -> Unit
                    }
                }
            }
            ACTION_SNOOZE -> {
                val id = intent.getStringExtra(AlertScheduler.EXTRA_EVENT_ID) ?: return
                androidx.core.app.NotificationManagerCompat.from(context).cancel(id.hashCode())
                val a = LeaveAlertStore.get(context, id) ?: return
                val at = System.currentTimeMillis() + 5 * 60_000L
                // Only snooze while the event has not started; the next refresh may re-time it from live traffic.
                if (at < a.eventStartMs) AlertScheduler.scheduleLeave(context, id, at)
            }
            AlertScheduler.ACTION_RECHECK, Intent.ACTION_BOOT_COMPLETED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> RefreshWorker.runNow(context)
        }
    }
}

