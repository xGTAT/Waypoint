package com.waypoint.app.alerts

enum class FireAction { NOTIFY, REARM, SKIP }
enum class AlarmKind { LEAVE, RECHECK, READY }
data class Arm(val eventId: String, val kind: AlarmKind, val atMs: Long)

/** Pure decisions for the alert path, kept free of Android types so they are unit-testable. */
object AlertPolicy {
    const val RECHECK_LEAD_MS = 600_000L
    const val READY_LEAD_MS = 600_000L

    /** True when the stored traffic is too old to show as current and a fired alert should kick a refresh. */
    fun staleTraffic(a: StoredAlert, nowMs: Long): Boolean = nowMs - a.computedAtMs > Notifier.FRESH_MS

    /** What the receiver does when a leave alarm fires for a stored alert. */
    fun onFire(a: StoredAlert, nowMs: Long): FireAction = when {
        a.eventStartMs <= nowMs -> FireAction.SKIP
        a.isDue(nowMs) -> FireAction.NOTIFY
        else -> FireAction.REARM
    }

    /** Alarms to restore for one stored alert. Past leave times are left to the worker's catch-up. */
    fun rearmPlan(a: StoredAlert, nowMs: Long): List<Arm> {
        if (a.leaveAtMs <= nowMs) return emptyList()
        val out = mutableListOf(Arm(a.eventId, AlarmKind.LEAVE, a.leaveAtMs))
        val recheck = a.leaveAtMs - RECHECK_LEAD_MS
        if (recheck > nowMs) out.add(Arm(a.eventId, AlarmKind.RECHECK, recheck))
        val ready = a.leaveAtMs - READY_LEAD_MS
        if (ready > nowMs) out.add(Arm(a.eventId, AlarmKind.READY, ready))
        return out
    }

    /** True only when the store write is durable. A throwing or failed write means: do not arm. */
    fun persisted(put: () -> Boolean): Boolean = try { put() } catch (e: Exception) { false }

    /** An interrupted cleanup leaves its marker set: ask for an immediate refresh run. */
    fun recoverIfInterrupted(pending: Boolean, runNow: () -> Unit): Boolean {
        if (pending) runNow()
        return pending
    }

    /** Google Maps directions to the stored destination, or null when the event has no coordinates. */
    fun mapsUrl(lat: Double?, lng: Double?, mode: String = "car"): String? {
        if (lat == null || lng == null) return null
        return "https://www.google.com/maps/dir/?api=1&destination=" + lat + "," + lng + "&travelmode=" + when(mode) { "bicycle" -> "bicycling"; "pedestrian" -> "walking"; "metro" -> "transit"; else -> "driving" }
    }

    /** Alert delivery permissions that are off: "exact_alarms" (alerts may be late) and/or "notifications" (alerts never show). */
    fun missingPermissions(exactAllowed: Boolean, canNotify: Boolean): List<String> = buildList {
        if (!exactAllowed) add("exact_alarms")
        if (!canNotify) add("notifications")
    }

    /** Interval between "have you left?" re-asks after the leave notification fires. */
    const val NAG_MS = 300_000L

    /** Next re-ask after a leave notification, or null once the event has started. */
    fun nextNagAtMs(nowMs: Long, eventStartMs: Long): Long? =
        (nowMs + NAG_MS).takeIf { it < eventStartMs }

    /**
     * Same departure place. "home" is always the same place; a live phone location matches
     * only within about 300 m. Unknown coordinates count as the same place: re-alerting
     * after the user said they left is the failure this exists to prevent.
     */
    fun sameOrigin(kindA: String, latA: Double?, lngA: Double?, kindB: String, latB: Double?, lngB: Double?): Boolean {
        if (kindA != kindB) return false
        if (kindA != "last_location") return true
        if (latA == null || lngA == null || latB == null || lngB == null) return true
        return kotlin.math.abs(latA - latB) <= 0.003 && kotlin.math.abs(lngA - lngB) <= 0.003
    }

    /** Same place, about 300 m. Unknown coordinates never match: a new-location event must still alert. */
    private fun nearDest(latA: Double?, lngA: Double?, latB: Double?, lngB: Double?): Boolean {
        if (latA == null || lngA == null || latB == null || lngB == null) return false
        return kotlin.math.abs(latA - latB) <= 0.003 && kotlin.math.abs(lngA - lngB) <= 0.003
    }

    /**
     * "I've left" was tapped for an event at this destination: stay quiet (and skip traffic calls)
     * for later events at the same destination today. An event at a different destination alerts
     * normally, with its plan computed from the current location.
     */
    fun departureSuppressesDestination(
        depDay: String, depDestLat: Double?, depDestLng: Double?,
        alertDay: String, evLat: Double?, evLng: Double?,
    ): Boolean = depDay == alertDay && nearDest(depDestLat, depDestLng, evLat, evLng)

    /** A departure recorded today from this alert's origin stops the alert from firing. */
    fun departureSuppresses(
        depDay: String, depKind: String, depLat: Double?, depLng: Double?,
        alertDay: String, alertKind: String, alertLat: Double?, alertLng: Double?,
    ): Boolean = depDay == alertDay && sameOrigin(depKind, depLat, depLng, alertKind, alertLat, alertLng)
}
