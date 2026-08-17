package com.waypoint.app.data.repository

import com.waypoint.app.data.api.WaypointApi
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.SyncResponse
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CalendarRepository @Inject constructor(
    private val api: WaypointApi,
) {
    /** Trigger a manual calendar sync on the backend. */
    suspend fun syncCalendar(): SyncResponse {
        return api.syncCalendar()
    }

    /** Fetch today's events from the backend. */
    suspend fun getTodaysEvents(): List<CalendarEventDto> {
        return api.getTodaysEvents()
    }
}
