package com.waypoint.app.ui.screens.schedule

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * DEBUG BUILDS ONLY (BuildConfig.DEBUG is a compile-time false in release): holds the Week tab in its loading state for a set time so the
 * loading frame can be compared with the loaded one. "week_delay" (ms) in the wp_debug_fixture prefs. Never touches the account or the server.
 */
@Composable
internal fun debugWeekLoading(): Boolean {
    if (!com.waypoint.app.BuildConfig.DEBUG) return false
    val ctx = LocalContext.current
    val delayMs = remember { ctx.getSharedPreferences("wp_debug_fixture", android.content.Context.MODE_PRIVATE).getInt("week_delay", -1) }
    if (delayMs < 0) return false
    val done by produceState(false) {
        kotlinx.coroutines.delay(delayMs.toLong())
        value = true
    }
    return !done
}

/**
 * DEBUG BUILDS ONLY: "week_mode" in the wp_debug_fixture prefs = "loading" (skeleton, held), "loaded" (synthetic events) or "error" (the
 * production empty-error state). Anything else, and every release build, returns null and the real Week state is used. Production precedence
 * is unchanged: in WeekContent loading wins over an error, an error wins over the empty text, and events draw below.
 */
@Composable
internal fun debugWeekMode(): String? {
    if (!com.waypoint.app.BuildConfig.DEBUG) return null
    val ctx = LocalContext.current
    return remember { ctx.getSharedPreferences("wp_debug_fixture", android.content.Context.MODE_PRIVATE).getString("week_mode", null)?.takeIf { it == "loading" || it == "loaded" || it == "error" } }
}

/** Synthetic events: today and the next two days, some with a place and some without. In memory only; nothing is read from the account or the server. */
internal fun debugWeekEvents(mode: String): List<com.waypoint.app.data.model.CalendarEventDto> {
    if (mode != "loaded") return emptyList()
    val zone = java.time.ZoneId.systemDefault()
    val titles = listOf("Morning standup", "Client call", "Lunch with a friend", "Dentist appointment", "Gym session", "Dinner out")
    val places = listOf("Office", "Client office", "Cafe", "Dental clinic", "Gym", "Restaurant")
    fun ev(id: Int, dayOffset: Long, hour: Int, placed: Boolean) = java.time.LocalDate.now(zone).plusDays(dayOffset).atTime(hour, 0).atZone(zone).let { t ->
        com.waypoint.app.data.model.CalendarEventDto(
            "wp-fx-w$id", titles[id - 1], t.toOffsetDateTime().toString(), t.plusHours(1).toOffsetDateTime().toString(),
            if (placed) places[id - 1] else null, if (placed) 18.52 + id * 0.01 else null, if (placed) 73.85 + id * 0.01 else null,
        )
    }
    return listOf(ev(1, 0, 9, true), ev(2, 0, 13, false), ev(3, 0, 17, true), ev(4, 1, 10, false), ev(5, 1, 15, true), ev(6, 2, 11, true))
}
