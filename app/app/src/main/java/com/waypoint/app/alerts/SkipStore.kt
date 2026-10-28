package com.waypoint.app.alerts

import android.content.Context

/**
 * Events the user said they are not going to ("Skip" on the leave alert). Kept until the
 * event starts, so syncs and re-arms do not bring its alerts or its leave pill back;
 * other events are unaffected. Entries expire once the event has started.
 */
object SkipStore {
    private fun prefs(c: Context) = c.getSharedPreferences("leave_skips", Context.MODE_PRIVATE)

    fun put(c: Context, eventId: String, eventStartMs: Long): Boolean =
        prefs(c).edit().putLong(eventId, eventStartMs).commit()

    /** Live skips only; expired entries (event already started) are pruned on read. */
    fun active(c: Context, nowMs: Long = System.currentTimeMillis()): Set<String> {
        val all = prefs(c).all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap()
        val live = SkipPolicy.activeIds(all, nowMs)
        val expired = all.keys - live
        if (expired.isNotEmpty()) {
            val e = prefs(c).edit()
            expired.forEach { e.remove(it) }
            e.apply()
        }
        return live
    }

    fun isSkipped(c: Context, eventId: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        eventId in active(c, nowMs)

    fun remove(c: Context, eventId: String) = prefs(c).edit().remove(eventId).apply()
}
