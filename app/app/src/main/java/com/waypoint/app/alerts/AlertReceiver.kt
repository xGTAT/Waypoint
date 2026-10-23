package com.waypoint.app.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlertScheduler.ACTION_LEAVE -> {
                val id = intent.getStringExtra(AlertScheduler.EXTRA_EVENT_ID) ?: return
                LeaveAlertStore.get(context, id)?.let {
                    // Skip if the event already started (e.g. moved or deleted since this alarm was set).
                    if (it.eventStartMs > System.currentTimeMillis()) Notifier.leaveNow(context, it)
                }
            }
            AlertScheduler.ACTION_RECHECK, Intent.ACTION_BOOT_COMPLETED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> RefreshWorker.runNow(context)
        }
    }
}

