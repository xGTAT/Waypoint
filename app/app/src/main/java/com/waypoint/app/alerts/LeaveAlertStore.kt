package com.waypoint.app.alerts

import android.content.Context
import org.json.JSONObject

/** Last plan fetched per event, so the alarm can say how old its traffic data is. */
data class StoredAlert(
    val eventId: String, val title: String, val leaveAtMs: Long, val eventStartMs: Long,
    val computedAtMs: Long, val buffer: Int, val travelMin: Int, val delayMin: Int,
    val altSavesMin: Int, val altLabel: String?, val origin: String,
)

object LeaveAlertStore {
    private fun prefs(c: Context) = c.getSharedPreferences("leave_alerts", Context.MODE_PRIVATE)

    fun put(c: Context, a: StoredAlert) {
        val o = JSONObject()
            .put("title", a.title).put("leaveAt", a.leaveAtMs).put("start", a.eventStartMs)
            .put("computed", a.computedAtMs).put("buffer", a.buffer).put("travel", a.travelMin)
            .put("delay", a.delayMin).put("altSaves", a.altSavesMin).put("altLabel", a.altLabel ?: "")
            .put("origin", a.origin)
        prefs(c).edit().putString(a.eventId, o.toString()).apply()
    }

    fun get(c: Context, eventId: String): StoredAlert? {
        val s = prefs(c).getString(eventId, null) ?: return null
        val o = JSONObject(s)
        return StoredAlert(
            eventId, o.getString("title"), o.getLong("leaveAt"), o.getLong("start"), o.getLong("computed"),
            o.getInt("buffer"), o.getInt("travel"), o.getInt("delay"), o.getInt("altSaves"),
            o.getString("altLabel").ifEmpty { null }, o.getString("origin"),
        )
    }

    fun ids(c: Context): Set<String> = prefs(c).all.keys

    fun remove(c: Context, eventId: String) = prefs(c).edit().remove(eventId).apply()
}
