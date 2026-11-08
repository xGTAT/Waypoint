package com.waypoint.app.alerts

import android.content.Context
import org.json.JSONObject

/** Last plan fetched per event, so the alarm can say how old its traffic data is. */
data class StoredAlert(
    val eventId: String, val title: String, val leaveAtMs: Long, val eventStartMs: Long,
    val computedAtMs: Long, val buffer: Int, val travelMin: Int, val delayMin: Int,
    val altSavesMin: Int, val altLabel: String?, val origin: String,
    val destLat: Double? = null, val destLng: Double? = null,
    val originLat: Double? = null, val originLng: Double? = null,
    /** When the leave notification last fired; null means the alarm never went off. */
    val firedAtMs: Long? = null,
    val travelMode: String = "car",
    val travelHighMin: Int = travelMin,
    val observationId: String? = null,
)

object LeaveAlertStore {
    private fun prefs(c: Context) = c.getSharedPreferences("leave_alerts", Context.MODE_PRIVATE)

    /** Synchronous commit: call off the main thread (the refresh worker does). False means the write is not durable. */
    fun put(c: Context, a: StoredAlert): Boolean {
        val o = JSONObject()
            .put("title", a.title).put("leaveAt", a.leaveAtMs).put("start", a.eventStartMs)
            .put("computed", a.computedAtMs).put("buffer", a.buffer).put("travel", a.travelMin)
            .put("delay", a.delayMin).put("altSaves", a.altSavesMin).put("altLabel", a.altLabel ?: "")
            .put("origin", a.origin).put("destLat", a.destLat ?: JSONObject.NULL).put("destLng", a.destLng ?: JSONObject.NULL)
            .put("originLat", a.originLat ?: JSONObject.NULL).put("originLng", a.originLng ?: JSONObject.NULL)
            .put("firedAt", a.firedAtMs ?: JSONObject.NULL)
            .put("travelMode", a.travelMode).put("travelHigh", a.travelHighMin).put("observationId", a.observationId ?: "")
        return prefs(c).edit().putString(a.eventId, o.toString()).commit()
    }

    fun get(c: Context, eventId: String): StoredAlert? {
        val s = prefs(c).getString(eventId, null) ?: return null
        val o = JSONObject(s)
        return StoredAlert(
            eventId, o.getString("title"), o.getLong("leaveAt"), o.getLong("start"), o.getLong("computed"),
            o.getInt("buffer"), o.getInt("travel"), o.getInt("delay"), o.getInt("altSaves"),
            o.getString("altLabel").ifEmpty { null }, o.getString("origin"),
            if (o.isNull("destLat")) null else o.getDouble("destLat"), if (o.isNull("destLng")) null else o.getDouble("destLng"),
            if (o.isNull("originLat")) null else o.getDouble("originLat"), if (o.isNull("originLng")) null else o.getDouble("originLng"),
            if (o.isNull("firedAt")) null else o.getLong("firedAt"),
            o.optString("travelMode", "car"), o.optInt("travelHigh", o.getInt("travel")), o.optString("observationId", "").ifEmpty { null },
        )
    }

    fun ids(c: Context): Set<String> = prefs(c).all.keys

    fun remove(c: Context, eventId: String) = prefs(c).edit().remove(eventId).apply()

    /** Stamp the alert as fired (called by the receiver when the notification posts). */
    fun markFired(c: Context, eventId: String) {
        get(c, eventId)?.let { put(c, it.copy(firedAtMs = System.currentTimeMillis())) }
    }
}

/**
 * An alarm that fires well before the stored leave time is a stale one (the event was
 * re-timed and an old alarm survived, which Android below 14 cannot list or cancel).
 * The right alarm is scheduled separately, so the early one stays silent. Alarms never fire early
 * on purpose, so a one-minute allowance covers clock rounding only.
 */
fun StoredAlert.isDue(nowMs: Long): Boolean = nowMs >= leaveAtMs - 60_000L
