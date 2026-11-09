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
