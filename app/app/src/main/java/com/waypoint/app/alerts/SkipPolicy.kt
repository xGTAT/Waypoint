package com.waypoint.app.alerts

/** Pure skip rules for "not going to this one event", kept Android-free for unit tests. */
object SkipPolicy {
    /** Ids whose event is still ahead; anything at or before now is expired and no longer skipped. */
    fun activeIds(entries: Map<String, Long>, nowMs: Long): Set<String> =
        entries.filterValues { it > nowMs }.keys
}
