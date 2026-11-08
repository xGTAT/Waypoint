package com.waypoint.app.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate

class AlertReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_SNOOZE = "com.waypoint.app.alerts.SNOOZE"
        const val ACTION_SKIP = "com.waypoint.app.alerts.SKIP"
        const val ACTION_OUTCOME = "com.waypoint.app.alerts.OUTCOME"
        const val ACTION_DEPARTED = "com.waypoint.app.alerts.DEPARTED"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlertScheduler.ACTION_READY -> {
                val id = intent.getStringExtra(AlertScheduler.EXTRA_EVENT_ID) ?: return
                val a = LeaveAlertStore.get(context,id) ?: return
                val now = System.currentTimeMillis()
                val readyAt = a.leaveAtMs - AlertPolicy.READY_LEAD_MS
                if (now < readyAt - 30_000L) { AlertScheduler.scheduleReady(context,id,readyAt); return }
                val departed = DepartureStore.get(context)
                if (now >= a.leaveAtMs || a.eventStartMs <= now) return
                if (departed != null && AlertPolicy.departureSuppressesDestination(departed.day,departed.destLat,departed.destLng,LocalDate.now().toString(),a.destLat,a.destLng)) return
                val prefs=context.getSharedPreferences("ready_notified",Context.MODE_PRIVATE)
                if (prefs.getLong(id,0L) != a.eventStartMs) {
                    prefs.edit().putLong(id,a.eventStartMs).commit()
                    Notifier.getReady(context,a)
                }
                RefreshWorker.runNow(context)
            }
            ACTION_OUTCOME -> {
                val id=intent.getStringExtra(AlertScheduler.EXTRA_EVENT_ID) ?: return
                val value=intent.getStringExtra("outcome") ?: return
                if (value !in setOf("on_time","late_5_10","late_15_plus")) return
                TripFeedbackWorker.recordOutcome(context,id,value)
                NotificationManagerCompat.from(context).cancel(("feedback"+id).hashCode())
            }
            AlertScheduler.ACTION_LEAVE -> {
                val id = intent.getStringExtra(AlertScheduler.EXTRA_EVENT_ID) ?: return
                val a = LeaveAlertStore.get(context, id)
                if (a == null) { AlertScheduler.cancel(context, id); return }
                val now = System.currentTimeMillis()
                // The user already said they left for this destination today: stay silent and stop.
                val dep = DepartureStore.get(context)
                if (dep != null && AlertPolicy.departureSuppressesDestination(
                        dep.day, dep.destLat, dep.destLng,
                        LocalDate.now().toString(), a.destLat, a.destLng,
                    )
                ) { AlertScheduler.cancel(context, id); return }
                when (AlertPolicy.onFire(a, now)) {
                    // A fire well past the stored leave time is a re-ask, not the first alert.
                    FireAction.NOTIFY -> {
                        LeaveAlertStore.markFired(context, id)
                        Notifier.leaveNow(context, a, now, nag = now >= a.leaveAtMs + 90_000L)
                        // Stale traffic at fire time means the pre-alert recheck never landed: refresh now so the next
                        // re-ask is fresh - but at most once per freshness window per event, so a broken traffic
                        // provider does not get a failing call on every nag.
                        if (AlertPolicy.staleTraffic(a, now) && now - PlanFetchLog.last(context, a.eventId) >= Notifier.FRESH_MS) RefreshWorker.runNow(context)
                        // Keep asking until the event starts or the user answers.
                        AlertPolicy.nextNagAtMs(now, a.eventStartMs)?.let {
                            AlertScheduler.scheduleLeave(context, id, it)
                        }
                    }
                    // Early or stale alarm for a re-timed event: stay silent and re-arm the stored time.
                    FireAction.REARM -> AlertScheduler.scheduleLeave(context, id, a.leaveAtMs)
                    // The event already started: drop the alert and its notification.
                    FireAction.SKIP -> AlertScheduler.cancel(context, id)
                }
            }
            ACTION_SKIP -> {
                val id = intent.getStringExtra(AlertScheduler.EXTRA_EVENT_ID) ?: return
                // Not going to this one event: remember it until it starts, so syncs do not re-arm it.
                LeaveAlertStore.get(context, id)?.let { SkipStore.put(context, id, it.eventStartMs) }
                AlertScheduler.cancel(context, id)
            }
            ACTION_SNOOZE -> {
                val id = intent.getStringExtra(AlertScheduler.EXTRA_EVENT_ID) ?: return
                NotificationManagerCompat.from(context).cancel(id.hashCode())
                val a = LeaveAlertStore.get(context, id) ?: return
                val at = System.currentTimeMillis() + 5 * 60_000L
                // Only snooze while the event has not started; the next refresh may re-time it from live traffic.
                if (at < a.eventStartMs) AlertScheduler.scheduleLeave(context, id, at)
            }
            ACTION_DEPARTED -> {
                val id = intent.getStringExtra(AlertScheduler.EXTRA_EVENT_ID) ?: return
                val a = LeaveAlertStore.get(context, id)
                if (a != null) {
                    TripFeedbackWorker.recordDeparture(context,a)
                    DepartureStore.put(context, Departure(a.origin, a.originLat, a.originLng, LocalDate.now().toString(), a.destLat, a.destLng))
                }
                // Stop this event's reminders, and every other alert for the same destination today.
                // An event at a different destination keeps its alert, computed from the current location.
                val today = LocalDate.now().toString()
                for (eid in LeaveAlertStore.ids(context).toList()) {
                    if (eid == id) { AlertScheduler.cancel(context, eid); continue }
                    val other = LeaveAlertStore.get(context, eid) ?: continue
                    if (a != null && AlertPolicy.departureSuppressesDestination(
                            today, a.destLat, a.destLng, today, other.destLat, other.destLng,
                        )
                    ) {
                        AlertScheduler.cancel(context, eid)
                    }
                }
            }
            AlertScheduler.ACTION_RECHECK, Intent.ACTION_BOOT_COMPLETED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> RefreshWorker.runNow(context)
        }
    }
}
