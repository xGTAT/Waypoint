package com.waypoint.app.alerts

enum class FireAction { NOTIFY, REARM, SKIP }
enum class AlarmKind { LEAVE, RECHECK }
data class Arm(val eventId: String, val kind: AlarmKind, val atMs: Long)

/** Pure decisions for the alert path, kept free of Android types so they are unit-testable. */
object AlertPolicy {
    const val RECHECK_LEAD_MS = 600_000L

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
    fun mapsUrl(lat: Double?, lng: Double?): String? {
        if (lat == null || lng == null) return null
        return "https://www.google.com/maps/dir/?api=1&destination=" + lat + "," + lng + "&travelmode=driving"
    }
}
