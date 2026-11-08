package com.waypoint.app.ui.screens.schedule

/** One row of the selected day as it last loaded: its 24-hour time text and whether it has a place (pin line) or not ("Where is this?" chip). */
data class WeekRowShape(val time: String, val placed: Boolean)

/** What today's Week list looked like on the last real load: its rows, and whether the "Live leave time" line showed (any row had a place). */
data class WeekShape(val rows: List<WeekRowShape>, val carLine: Boolean)

/**
 * Remembered per account, screen width, font scale and density, like the Home shape, and stamped with the day it was taken: it is only used
 * on that same calendar day. Holds times and place flags only, never titles or places. Sign-out and a saved-data delete remove every week_shape_ entry ([clearAll]).
 */
object WeekShapeCache {
    private const val FILE = "wp_ui_hints"
    fun key(ctx: android.content.Context, account: String?): String? {
        account ?: return null
        val c = ctx.resources.configuration
        return "week_shape_${account}_${c.screenWidthDp}_${c.fontScale}_${ctx.resources.displayMetrics.density}"
    }
    /** Only a shape taken on [today] is returned; yesterday's list is never shown as today's. */
    fun read(ctx: android.content.Context, key: String, today: java.time.LocalDate): WeekShape? =
        decode(ctx.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE).getString(key, null), today)

    /** Stored text back to a shape, or null when it is missing, malformed or from another day. */
    fun decode(stored: String?, today: java.time.LocalDate): WeekShape? {
        stored ?: return null
        if (stored.substringBefore('@', "") != today.toString()) return null
        val raw = stored.substringAfter('@', "")
        val head = raw.substringBefore(';', "")
        if (head != "0" && head != "1") return null
        val rows = raw.substringAfter(';', "").split(',').filter { it.isNotEmpty() }.map {
            val t = it.substringBefore('/'); val f = it.substringAfter('/', "")
            if (!Regex("\\d{2}:\\d{2}").matches(t) || (f != "0" && f != "1")) return null
            WeekRowShape(t, f == "1")
        }
        return WeekShape(rows, head == "1")
    }

    fun encode(shape: WeekShape, today: java.time.LocalDate): String =
        today.toString() + "@" + (if (shape.carLine) "1" else "0") + ";" + shape.rows.joinToString(",") { it.time + "/" + (if (it.placed) "1" else "0") }

    /** The stored keys that hold a week shape, so clearing never touches other hints in the file. */
    fun weekKeys(all: Collection<String>): List<String> = all.filter { it.startsWith("week_shape_") }

    /** Removes every stored week shape (all accounts), on sign-out and after saved data is deleted. */
    fun clearAll(ctx: android.content.Context) = clearAll(ctx.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE))

    fun clearAll(p: android.content.SharedPreferences) {
        val e = p.edit()
        weekKeys(p.all.keys).forEach { e.remove(it) }
        e.apply()
    }

    fun write(ctx: android.content.Context, key: String, shape: WeekShape, today: java.time.LocalDate) {
        ctx.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE).edit().putString(key, encode(shape, today)).apply()
    }
}

/** The shape of [day]'s list, in the order WeekContent draws it. */
fun weekShapeOf(events: List<com.waypoint.app.data.model.CalendarEventDto>, day: java.time.LocalDate): WeekShape {
    val zone = java.time.ZoneId.systemDefault()
    val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
    val rows = events.mapNotNull { e ->
        val t = java.time.OffsetDateTime.parse(e.startTime).atZoneSameInstant(zone)
        if (t.toLocalDate() == day) WeekRowShape(t.format(fmt), e.lat != null) else null
    }
    return WeekShape(rows, rows.any { it.placed })
}
