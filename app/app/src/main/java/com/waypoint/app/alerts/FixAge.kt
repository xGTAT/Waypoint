package com.waypoint.app.alerts

/** How old a phone location fix may be before it is not reported, and the age to send with it. */
internal object FixAge {
    const val MAX_MS = 10 * 60_000L

    /** Age in whole seconds to send with the fix, or null when it is too old to report. A fix stamped in the future (clock skew) counts as just now. */
    fun usableAgeSeconds(nowMs: Long, fixMs: Long): Long? {
        val age = nowMs - fixMs
        return if (age > MAX_MS) null else age.coerceAtLeast(0L) / 1000
    }
}
