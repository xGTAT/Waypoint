package com.waypoint.app.ui.screens.home

import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.DispatchPlanDto
import java.time.OffsetDateTime
import java.time.ZoneId

/** Pure selection rules for the Home route pill/card, kept out of the ViewModel so they can be unit-tested without fakes. */
internal object LaterSelection {
    /** The first event that has not started yet. */
    fun next(events: List<CalendarEventDto>, nowMs: Long): CalendarEventDto? =
        events.firstOrNull { OffsetDateTime.parse(it.startTime).toInstant().toEpochMilli() > nowMs }

    /**
     * Located events that start after now, on the same LOCAL day as now, excluding the first event, without duplicate ids.
     * No cap. An event without a place (or with only one coordinate) is never included, and the first event having no place
     * does not remove the later ones.
     */
    fun later(events: List<CalendarEventDto>, firstId: String?, nowMs: Long, zone: ZoneId): List<CalendarEventDto> {
        val today = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return events.filter {
            val start = OffsetDateTime.parse(it.startTime)
            start.toInstant().toEpochMilli() > nowMs && start.atZoneSameInstant(zone).toLocalDate() == today
        }.filter { it.id != firstId && it.lat != null && it.lng != null }.distinctBy { it.id }
    }

    /** The pill leads with the first event's plan, or the first later plan when the first event has none. Null = no pill. */
    fun pillPlan(leave: LeavePlanState, later: List<LaterPlan>): DispatchPlanDto? =
        (leave as? LeavePlanState.Live)?.plan ?: later.firstNotNullOfOrNull { (it.state as? LeavePlanState.Live)?.plan }
}
