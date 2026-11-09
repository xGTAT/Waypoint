package com.waypoint.app.ui.screens.home

import com.waypoint.app.data.model.CalendarEventDto

/** Where the user was last seen: a point on the map and when they were there. */
data class LastLocation(val lat: Double, val lng: Double, val seenAtMs: Long)

/** Pure pick of the last-seen point, kept free of Android types so it is unit-testable. */
object LastLocationSelection {
    /**
     * The point for the quiet map state (nothing located left today): the freshest phone fix when
     * "Trips start from my location" is on, otherwise the most recent event with a real place
     * (the user was last seen there when it ended). Null when neither exists.
     */
    fun pick(events: List<CalendarEventDto>, startFromLocation: Boolean, fix: LastLocation?): LastLocation? {
        if (startFromLocation && fix != null) return fix
        return events
            .filter { it.lat != null && it.lng != null && !(it.lat == 0.0 && it.lng == 0.0) }
            .maxByOrNull { runCatching { java.time.OffsetDateTime.parse(it.startTime).toInstant().toEpochMilli() }.getOrDefault(0L) }
            ?.let { e ->
                LastLocation(e.lat!!, e.lng!!,
                    runCatching { java.time.OffsetDateTime.parse(e.endTime).toInstant().toEpochMilli() }.getOrDefault(0L))
            }
    }
}

/** Encoding and live/cache merge for the device-local last-seen fix, free of Android types for unit tests. */
object LastSeenCache {
    fun encode(l: LastLocation): String = "${l.lat},${l.lng},${l.seenAtMs}"

    fun decode(s: String?): LastLocation? {
        val p = s?.split(',') ?: return null
        if (p.size != 3) return null
        val lat = p[0].toDoubleOrNull() ?: return null
        val lng = p[1].toDoubleOrNull() ?: return null
        val t = p[2].toLongOrNull() ?: return null
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        return LastLocation(lat, lng, t)
    }

    /** The live fix wins; the cached one stands in when location is off or no fix is available. */
    fun resolve(live: LastLocation?, cached: LastLocation?): LastLocation? = live ?: cached
}

/** Camera framing for the last-seen point, kept free of Android types so it is unit-testable. */
object LastSeenCamera {
    /**
     * Padding (px, left/top/right/bottom) that centers the point in the visible map strip above the
     * sheet: everything below sheetTopPx is padded out, so the camera's focal point lands in the
     * middle of what is still visible.
     */
    fun padding(mapHeightPx: Int, sheetTopPx: Float): DoubleArray {
        val bottom = (mapHeightPx.toDouble() - sheetTopPx).coerceIn(0.0, mapHeightPx.toDouble())
        return doubleArrayOf(0.0, 0.0, 0.0, bottom)
    }
}


/** When the last-seen recenter button shows, kept free of Android types so it is unit-testable. */
object LastSeenRecenter {
    /** Matches MapLibre OnCameraMoveStartedListener.REASON_API_GESTURE: the user dragged or pinched the map. */
    const val GESTURE_REASON = 1

    /** A hand gesture moves the camera away from the opening view; programmed eases and animations do not. */
    fun movedAway(currentlyAway: Boolean, moveReason: Int): Boolean = currentlyAway || moveReason == GESTURE_REASON

    /** The button exists only in the last-seen state, and only once the user left the opening view. */
    fun visible(isLastSeenState: Boolean, movedAway: Boolean): Boolean = isLastSeenState && movedAway
}
