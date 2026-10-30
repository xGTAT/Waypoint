package com.waypoint.app.ui.screens.home

import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.DispatchPlanDto
import java.time.OffsetDateTime
import java.time.ZoneId

/** Pure selection rules for the Home route pill/card, kept out of the ViewModel so they can be unit-tested without fakes. */
internal object LaterSelection {
    /** Skip live plan calls for events starting further ahead than this: a leave time hours out is not useful and each plan costs a TomTom lookup. */
    const val PLAN_WINDOW_MS: Long = 3 * 60 * 60 * 1000

    /** True when fetching a live leave-time plan for an event starting at startMs is worth a traffic lookup. */
    fun planWorthFetching(startMs: Long, nowMs: Long): Boolean = startMs - nowMs <= PLAN_WINDOW_MS

    /** The first timed event that has not started yet and is not skipped by the user.
     * All-day events never get a leave time, so they are never picked. */
    fun next(events: List<CalendarEventDto>, nowMs: Long, skipped: Set<String> = emptySet()): CalendarEventDto? =
        events.firstOrNull { it.id !in skipped && !it.isAllDay && OffsetDateTime.parse(it.startTime).toInstant().toEpochMilli() > nowMs }

    /**
     * Located events that start after now, on the same LOCAL day as now, excluding the first event, without duplicate ids.
     * No cap. An event without a place (or with only one coordinate) is never included, and the first event having no place
     * does not remove the later ones.
     */
    fun later(events: List<CalendarEventDto>, firstId: String?, nowMs: Long, zone: ZoneId, skipped: Set<String> = emptySet()): List<CalendarEventDto> {
        val today = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return events.filter {
            val start = OffsetDateTime.parse(it.startTime)
            !it.isAllDay && start.toInstant().toEpochMilli() > nowMs && start.atZoneSameInstant(zone).toLocalDate() == today
        }.filter { it.id != firstId && it.id !in skipped && it.lat != null && it.lng != null }.distinctBy { it.id }
    }

    /** The pill leads with the first event's plan, or the first later plan when the first event has none. Null = no pill. */
    fun pillPlan(leave: LeavePlanState, later: List<LaterPlan>): DispatchPlanDto? =
        (leave as? LeavePlanState.Live)?.plan ?: later.firstNotNullOfOrNull { (it.state as? LeavePlanState.Live)?.plan }
}
