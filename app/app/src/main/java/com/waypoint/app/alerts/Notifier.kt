package com.waypoint.app.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.waypoint.app.MainActivity
import com.waypoint.app.R
import java.text.DateFormat
import java.util.Date

object Notifier {
    private const val CHANNEL = "leave_alerts"
    /** Traffic older than this is not described as current. */
    const val FRESH_MS = 15 * 60_000L

    fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL, "Leave alerts", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Tells you when to leave for an event"
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    fun canNotify(c: Context) =
        Build.VERSION.SDK_INT < 33 ||
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun body(a: StoredAlert, nowMs: Long): String {
        val age = (nowMs - a.computedAtMs) / 60_000
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(a.computedAtMs))
        val sb = StringBuilder()
        if (a.travelMode == "metro") {
            sb.append("${a.travelMin}-${a.travelHighMin} min by metro + ${a.buffer} min early. Scheduled estimate, no live delays. Walking access is approximate. Schedule checked $time.")
        } else if (nowMs - a.computedAtMs <= FRESH_MS) {
            sb.append("${a.travelMin}-${a.travelHighMin} min by ${modeLabel(a.travelMode)}")
            if (a.delayMin >= 3) sb.append(" (+${a.delayMin} min traffic)")
            sb.append(" + ${a.buffer} min early. Traffic checked ${if (age < 1) "just now" else "$age min ago"}.")
        } else {
            sb.append("Traffic could not be refreshed (last checked $time, ${age} min ago). ")
            sb.append("Estimate then: ${a.travelMin}-${a.travelHighMin} min by ${modeLabel(a.travelMode)} + ${a.buffer} min early. Allow extra time.")
        }
        if (nowMs - a.computedAtMs <= FRESH_MS && a.altSavesMin >= 3 && a.altLabel != null) {
            sb.append(" Usual route is busy: ${a.altLabel} saves about ${a.altSavesMin} min.")
        }
        return sb.toString()
    }

    /**
     * The leave alert. It is ongoing (not swipe-dismissable) and re-posts every few minutes
     * until the event starts, so it keeps asking until the user taps "I've left" - after
     * which no event leaving from the same place alerts again today.
     * [nag] is true for the re-asks, which ask the question instead of announcing the time.
     */
    fun leaveNow(c: Context, a: StoredAlert, nowMs: Long = System.currentTimeMillis(), nag: Boolean = false) {
        if (!canNotify(c)) return
        ensureChannel(c)
        val open = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val departed = PendingIntent.getBroadcast(
            c, a.eventId.hashCode() + 2,
            Intent(c, AlertReceiver::class.java).setAction(AlertReceiver.ACTION_DEPARTED).putExtra(AlertScheduler.EXTRA_EVENT_ID, a.eventId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val skip = PendingIntent.getBroadcast(
            c, a.eventId.hashCode() + 3,
            Intent(c, AlertReceiver::class.java).setAction(AlertReceiver.ACTION_SKIP).putExtra(AlertScheduler.EXTRA_EVENT_ID, a.eventId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = body(a, nowMs)
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_waypoint)
            .setContentTitle(if (nag) "Have you left for ${a.title}?" else "Time to leave for ${a.title}")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setOngoing(true).setAutoCancel(false)
            .addAction(0, "Left", departed)
            .addAction(0, "Skip", skip)
            .setContentIntent(open)
        val url = AlertPolicy.mapsUrl(a.destLat, a.destLng, a.travelMode)
        if (url != null) {
            val maps = PendingIntent.getActivity(
                c, a.eventId.hashCode() + 1, Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            n.addAction(0, "Maps", maps)
        }
        NotificationManagerCompat.from(c).notify(a.eventId.hashCode(), n.build())
    }

    private fun modeLabel(mode: String) = when(mode) { "bicycle" -> "bicycle"; "pedestrian" -> "foot"; "metro" -> "metro"; else -> "car" }

    fun getReady(c: Context, a: StoredAlert) {
        if (!canNotify(c)) return
        ensureChannel(c)
        val time = java.time.Instant.ofEpochMilli(a.leaveAtMs).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_stat_waypoint)
            .setContentTitle("Get ready to leave for ${a.title}")
            .setContentText("Leave by $time").setAutoCancel(true).setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT).build()
        NotificationManagerCompat.from(c).notify(("ready"+a.eventId).hashCode(), n)
    }

    fun askOutcome(c: Context, id: String, title: String) {
        if (!canNotify(c)) return
        ensureChannel(c)
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_stat_waypoint)
            .setContentTitle("Did you make it to $title on time?").setAutoCancel(true)
        for ((value,label) in listOf("on_time" to "On time", "late_5_10" to "5-10 late", "late_15_plus" to "15+ late")) {
            val action = PendingIntent.getBroadcast(c,(id+value).hashCode(),Intent(c,AlertReceiver::class.java)
                .setAction(AlertReceiver.ACTION_OUTCOME).putExtra(AlertScheduler.EXTRA_EVENT_ID,id).putExtra("outcome",value),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            n.addAction(0,label,action)
        }
        NotificationManagerCompat.from(c).notify(("feedback"+id).hashCode(),n.build())
    }
    fun feedbackStatus(c: Context, id: String, message: String?) {
        FeedbackStatusStore.set(c,id,message)
        val notificationId = ("feedback-status"+id).hashCode()
        val manager = NotificationManagerCompat.from(c)
        if (message == null) { manager.cancel(notificationId); return }
        if (!canNotify(c)) return
        ensureChannel(c)
        val open = PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(notificationId,NotificationCompat.Builder(c,CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_waypoint).setContentTitle("Trip feedback")
            .setContentText(message).setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build())
    }

}
