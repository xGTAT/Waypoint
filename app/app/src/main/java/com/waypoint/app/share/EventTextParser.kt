package com.waypoint.app.share

import java.time.LocalDate
import java.util.Locale

/**
 * Best-effort parser for text shared into Waypoint ("Share to Waypoint"): pulls a
 * title, a day and a time out of free text (a forwarded message, a copied invite).
 * Everything is editable in the confirm screen afterwards; wrong guesses cost one tap.
 */
object EventTextParser {

    data class Parsed(
        val title: String,
        val day: LocalDate,
        val startMin: Int?,
        val endMin: Int?,
        val placeText: String?,
    )

    private val WEEKDAYS = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
    private val MONTHS = listOf("january", "february", "march", "april", "may", "june", "july",
        "august", "september", "october", "november", "december")

    fun parse(raw: String, today: LocalDate = LocalDate.now()): Parsed {
        val text = raw.trim()
        val lower = text.lowercase(Locale.ENGLISH)

        var day = today
        Regex("\\btomorrow\\b").find(lower)?.let { day = today.plusDays(1) }
        Regex("\\btoday\\b").find(lower)?.let { day = today }
        for ((i, name) in WEEKDAYS.withIndex()) {
            if (Regex("\\b${name.take(3)}(?:day)?\\b").containsMatchIn(lower)) {
                val target = i + 1
                var d = today
                while (d.dayOfWeek.value != target) d = d.plusDays(1)
                if (d == today) d = today  // same weekday means today
                day = d
                break
            }
        }
        // "on 5 Nov" / "5 November" / "5/11" / "05-11"
        Regex("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(${MONTHS.joinToString("|")})\\b").find(lower)?.let { m ->
            val d = m.groupValues[1].toInt(); val mo = MONTHS.indexOf(m.groupValues[2]) + 1
            day = resolveYear(today, mo, d)
        } ?: Regex("\\bon\\s+(\\d{1,2})(?:st|nd|rd|th)?\\s+(${MONTHS.joinToString("|")})\\b").find(lower)?.let { m ->
            val d = m.groupValues[1].toInt(); val mo = MONTHS.indexOf(m.groupValues[2]) + 1
            day = resolveYear(today, mo, d)
        } ?: Regex("\\b(\\d{1,2})[/.-](\\d{1,2})(?:[/.-](\\d{2,4}))?\\b").find(lower)?.let { m ->
            val d = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt()
            if (mo in 1..12 && d in 1..31) {
                val y = m.groupValues.getOrNull(3)?.takeIf { it.isNotEmpty() }?.toInt()
                day = if (y != null) LocalDate.of(if (y < 100) 2000 + y else y, mo, d) else resolveYear(today, mo, d)
            }
        }

        val times = findTimes(lower)
        val startMin = times.firstOrNull()
        val endMin = times.getOrNull(1) ?: startMin?.let { it + 60 }

        val title = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
            ?.take(80)?.ifBlank { null } ?: "New event"
        val placeText = Regex("(?:at|venue|location|place)\\s*[:\\-]?\\s*([^\\n,]{3,40})", RegexOption.IGNORE_CASE)
            .find(lower)?.groupValues?.get(1)?.trim()

        return Parsed(title, day, startMin, endMin, placeText)
    }

    private fun resolveYear(today: LocalDate, month: Int, day: Int): LocalDate {
        var d = try { LocalDate.of(today.year, month, day) } catch (_: Exception) { return today }
        if (d.isBefore(today)) d = try { d.plusYears(1) } catch (_: Exception) { d }
        return d
    }

    /** All time-of-day mentions in minutes: "5pm", "5:30 pm", "17:00", "noon". */
    private fun findTimes(lower: String): List<Int> {
        val out = mutableListOf<Int>()
        if (Regex("\\bnoon\\b").containsMatchIn(lower)) out += 12 * 60
        for (m in Regex("\\b(\\d{1,2})[:.](\\d{2})\\s*(am|pm)?\\b").findAll(lower)) {
            var h = m.groupValues[1].toInt(); val min = m.groupValues[2].toInt()
            val ap = m.groupValues[3]
            if (min > 59 || h > 24) continue
            if (ap == "pm" && h < 12) h += 12
            if (ap == "am" && h == 12) h = 0
            if (h > 23) continue
            out += h * 60 + min
        }
        for (m in Regex("\\b(\\d{1,2})\\s*(am|pm)\\b").findAll(lower)) {
            var h = m.groupValues[1].toInt()
            if (h > 12 || h == 0) continue
            if (m.groupValues[2] == "pm" && h < 12) h += 12
            if (m.groupValues[2] == "am" && h == 12) h = 0
            if (out.none { it == h * 60 }) out += h * 60
        }
        return out.sorted()
    }
}
