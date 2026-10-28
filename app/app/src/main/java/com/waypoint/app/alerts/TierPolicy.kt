package com.waypoint.app.alerts

import android.content.Context

/**
 * The adaptive refresh cadence: how often an event's plan is worth a traffic call,
 * by how far away the event is. Far events get arrive-by (historical) estimates that
 * barely change, so they are refreshed less. Pure decisions, Android-free, unit-testable.
 */
object TierPolicy {
    const val FAR_MIN = 180L
    const val MID_MIN = 60L
    const val FAR_INTERVAL_MS = 3_600_000L   // > 3 h out: hourly
    const val MID_INTERVAL_MS = 1_800_000L   // 1-3 h out: every 30 min

    /** 0 inside the last hour: the 15-min worker, recheck alarm and fire-time refresh all apply. */
    fun refreshIntervalMs(minutesToStart: Long): Long = when {
        minutesToStart > FAR_MIN -> FAR_INTERVAL_MS
        minutesToStart > MID_MIN -> MID_INTERVAL_MS
        else -> 0L
    }

    /** True when this event's last plan fetch is old enough to repeat on this run. */
    fun due(lastFetchMs: Long, nowMs: Long, minutesToStart: Long): Boolean {
        val interval = refreshIntervalMs(minutesToStart)
        return interval == 0L || nowMs - lastFetchMs >= interval
    }
}

/** When each event's plan was last fetched from the backend, for the tiered cadence. */
object PlanFetchLog {
    private fun prefs(c: Context) = c.getSharedPreferences("plan_fetch_log", Context.MODE_PRIVATE)

    fun last(c: Context, eventId: String): Long = prefs(c).getLong(eventId, 0L)

    fun mark(c: Context, eventId: String, atMs: Long) {
        prefs(c).edit().putLong(eventId, atMs).apply()
    }

    fun remove(c: Context, eventId: String) {
        prefs(c).edit().remove(eventId).apply()
    }
}
