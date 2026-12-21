package com.waypoint.app.ui.screens.home

import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.DispatchPlanDto
import com.waypoint.app.data.model.RouteSummaryDto
import java.time.Instant
import java.time.ZoneOffset

/**
 * DEBUG BUILDS ONLY (BuildConfig.DEBUG is a compile-time false in release). Synthetic Home route data so the pill, card and map lines can be
 * checked without a calendar, an account, the backend or any routing provider. "home_routes" in the wp_debug_fixture prefs:
 *   multi      first event + 3 later (one at the same place as the first)
 *   later_only first event has no place, 2 later located events
 *   many       first event + 7 later (no silent cap)
 *   single     one placed event and no plan at all: the single-dot map with no leave time yet
 * Everything is built in memory from fixed made-up coordinates; nothing is written to the account, the server, the calendar or the alert store,
 * and no worker or network call runs while it is set (HomeViewModel returns before loading, planning or syncing).
 */
internal object DebugRouteFixture {
    private val HOME = 18.5515 to 73.9400
    private val A = 18.5679 to 73.9143
    private val B = 18.5480 to 73.9030
    private val D = 18.5089 to 73.9260
    private val E = 18.5800 to 73.9100
    private val F = 18.4500 to 73.9000
    private val G = 18.5100 to 73.9400
    private val H = 18.5400 to 73.7800
    private val I = 18.4700 to 73.8800

    fun mode(ctx: android.content.Context): String? {
        if (!com.waypoint.app.BuildConfig.DEBUG) return null
        val m = ctx.getSharedPreferences("wp_debug_fixture", android.content.Context.MODE_PRIVATE).getString("home_routes", null)
        return m?.takeIf { it == "single" || it == "multi" || it == "later_only" || it == "many" }
    }

    fun active(ctx: android.content.Context) = mode(ctx) != null

    /**
     * Optional variants for the same fixture (DEBUG only, same prefs file):
     *   home_title_len  total characters of every event title (0 or unset = the short fixture titles), to check wrapping and ellipsis
     *   home_stale_min  minutes ago the plans were computed (>= 10 draws the stale lines; 0 or unset = fresh)
     */
    class Opts(val titleLen: Int = 0, val staleMin: Int = 0)

    fun opts(ctx: android.content.Context): Opts {
        if (!com.waypoint.app.BuildConfig.DEBUG) return Opts()
        val p = ctx.getSharedPreferences("wp_debug_fixture", android.content.Context.MODE_PRIVATE)
        return Opts(p.getInt("home_title_len", 0).coerceIn(0, 300), p.getInt("home_stale_min", 0).coerceIn(0, 1440))
    }

    internal fun longTitle(base: String, len: Int): String =
        if (len <= base.length) base else (base + " " + "Very long event title that keeps going ".repeat(len / 30 + 1)).take(len)

    private fun line(to: Pair<Double, Double>): List<List<Double>> =
        (0..24).map { i -> val t = i / 24.0; listOf(HOME.first + (to.first - HOME.first) * t + 0.004 * Math.sin(t * Math.PI), HOME.second + (to.second - HOME.second) * t) }

    private fun plan(id: String, title: String, to: Pair<Double, Double>, startMs: Long, travelMin: Int, alt: Boolean, computedMs: Long): DispatchPlanDto {
        val leave = startMs - (travelMin + 15) * 60_000L
        fun iso(ms: Long) = Instant.ofEpochMilli(ms).atOffset(ZoneOffset.UTC).toString()
        val url = "https://www.google.com/maps/dir/?api=1&origin=${HOME.first},${HOME.second}&destination=${to.first},${to.second}&travelmode=driving"
        return DispatchPlanDto(
            eventId = id, title = title, eventStart = iso(startMs), origin = "home", bufferMinutes = 15, bufferSource = "general",
            leaveAt = iso(leave), state = "upcoming",
            usual = RouteSummaryDto(line(to), "Usual route", travelMin * 700, travelMin, travelMin - 6, 6, false, url),
            alternative = if (alt) RouteSummaryDto(line(to).map { listOf(it[0] + 0.002, it[1] - 0.002) }, "Faster route", travelMin * 650, travelMin - 4, travelMin - 6, 2, false, url) else null,
            message = "Traffic checked just now.", computedAt = iso(computedMs),
        )
    }

    /**
     * Believable names, so a screenshot of this fixture reads like a real day instead of a test rig.
     * Still fixture data: nothing here is read from the account, the calendar or the server.
     */
    private fun eventTitle(id: String): String = when (id) {
        "wp-fx-0" -> "Morning standup"
        "wp-fx-1" -> "Client call"
        "wp-fx-2" -> "Lunch with a friend"
        "wp-fx-3" -> "Dentist appointment"
        "wp-fx-4" -> "Pick up a parcel"
        "wp-fx-5" -> "Gym session"
        "wp-fx-6" -> "Train to catch"
        else -> "Call with a friend"
    }

    private fun placeName(id: String): String = when (id) {
        "wp-fx-0" -> "Office"
        "wp-fx-1" -> "Client office"
        "wp-fx-2" -> "Office"
        "wp-fx-3" -> "Mall"
        "wp-fx-4" -> "Airport"
        "wp-fx-5" -> "Hospital"
        "wp-fx-6" -> "Railway station"
        else -> "Gym"
    }

    class Data(val events: List<CalendarEventDto>, val first: DispatchPlanDto?, val later: List<LaterPlan>, val firstTitle: String?)

    fun build(mode: String, nowMs: Long = System.currentTimeMillis(), opts: Opts = Opts()): Data {
        fun iso(ms: Long) = Instant.ofEpochMilli(ms).atOffset(ZoneOffset.UTC).toString()
        fun ev(id: String, title: String, at: Long, to: Pair<Double, Double>?) = CalendarEventDto(
            id, title, iso(at), iso(at + 3_600_000L), if (to != null) placeName(id) else null, to?.first, to?.second,
        )
        val m = 60_000L
        val computedMs = nowMs - opts.staleMin * m
        fun title(base: String) = if (opts.titleLen > 0) longTitle(base, opts.titleLen) else base
        val laterPts = when (mode) {
            "single" -> emptyList()
            "later_only" -> listOf(B, D)
            "many" -> listOf(B, D, E, F, G, H, I)
            else -> listOf(B, A, D)          // A = same place as the first event
        }
        val firstPt = if (mode == "later_only") null else A
        val t0 = nowMs + 90 * m
        val first = ev("wp-fx-0", title(eventTitle("wp-fx-0")), t0, firstPt)
        val laterEv = laterPts.mapIndexed { i, p -> ev("wp-fx-${i + 1}", title(eventTitle("wp-fx-${i + 1}")), t0 + (i + 1) * 40 * m, p) }
        val laterPlans = laterEv.mapIndexed { i, e ->
            val p = laterPts[i]
            LaterPlan(e.id, e.title!!, LeavePlanState.Live(plan(e.id, e.title!!, p, t0 + (i + 1) * 40 * m, 18 + i * 3, false, computedMs)), p.first, p.second)
        }
        val firstPlan = if (mode == "single") null else firstPt?.let { plan(first.id, first.title!!, it, t0, 22, true, computedMs) }
        return Data(listOf(first) + laterEv, firstPlan, laterPlans, first.title)
    }
}
