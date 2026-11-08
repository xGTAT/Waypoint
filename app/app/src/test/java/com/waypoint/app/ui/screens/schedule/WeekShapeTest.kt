package com.waypoint.app.ui.screens.schedule

import android.content.SharedPreferences
import com.waypoint.app.data.model.CalendarEventDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The Week skeleton hint: encoding, same-day validity, malformed input, and that clearing removes only week shapes. */
class WeekShapeTest {
    private val today = LocalDate.of(2026, 10, 27)
    private val shape = WeekShape(listOf(WeekRowShape("09:00", true), WeekRowShape("13:00", false)), true)

    @Test fun roundTrip() {
        assertEquals(shape, WeekShapeCache.decode(WeekShapeCache.encode(shape, today), today))
    }

    @Test fun emptyDayRoundTrips() {
        val empty = WeekShape(emptyList(), false)
        assertEquals(empty, WeekShapeCache.decode(WeekShapeCache.encode(empty, today), today))
    }

    @Test fun otherDayIsNotUsed() {
        assertNull(WeekShapeCache.decode(WeekShapeCache.encode(shape, today), today.plusDays(1)))
        assertNull(WeekShapeCache.decode(WeekShapeCache.encode(shape, today), today.minusDays(1)))
    }

    @Test fun malformedIsNull() {
        assertNull(WeekShapeCache.decode(null, today))
        assertNull(WeekShapeCache.decode("", today))
        assertNull(WeekShapeCache.decode("$today@2;09:00/1", today))
        assertNull(WeekShapeCache.decode("$today@1;9:00/1", today))
        assertNull(WeekShapeCache.decode("$today@1;09:00/7", today))
        assertNull(WeekShapeCache.decode("garbage", today))
    }

    @Test fun onlyWeekKeysAreCleared() {
        assertEquals(listOf("week_shape_a_360_1.0_2.6"), WeekShapeCache.weekKeys(listOf("home_shape_a_360_1.0_2.6", "week_shape_a_360_1.0_2.6", "other")))
    }

    @Test fun clearAllRemovesWeekShapesOnly() {
        val p = FakePrefs(mutableMapOf("week_shape_a" to "x", "week_shape_b" to "y", "home_shape_a" to "keep"))
        WeekShapeCache.clearAll(p)
        assertEquals(setOf("home_shape_a"), p.all.keys)
    }

    @Test fun shapeOfFollowsTheDayAndPlaces() {
        val zone = java.time.ZoneId.systemDefault()
        fun ev(id: Int, day: LocalDate, h: Int, placed: Boolean): CalendarEventDto {
            val t = day.atTime(h, 0).atZone(zone)
            return CalendarEventDto("e$id", "t$id", t.toOffsetDateTime().toString(), t.plusHours(1).toOffsetDateTime().toString(),
                if (placed) "p" else null, if (placed) 18.5 else null, if (placed) 73.8 else null)
        }
        val s = weekShapeOf(listOf(ev(1, today, 9, true), ev(2, today, 13, false), ev(3, today.plusDays(1), 10, true)), today)
        assertEquals(listOf(WeekRowShape("09:00", true), WeekRowShape("13:00", false)), s.rows)
        assertTrue(s.carLine)
        assertTrue(!weekShapeOf(listOf(ev(2, today, 13, false)), today).carLine)
    }

    private class FakePrefs(val m: MutableMap<String, String>) : SharedPreferences {
        override fun getAll(): MutableMap<String, *> = m
        override fun getString(k: String?, d: String?) = m[k] ?: d
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            val removed = mutableListOf<String>(); val put = mutableMapOf<String, String>()
            override fun putString(k: String, v: String?) = apply { if (v != null) put[k] = v }
            override fun remove(k: String) = apply { removed += k }
            override fun apply() { removed.forEach { m.remove(it) }; m.putAll(put) }
            override fun commit(): Boolean { apply(); return true }
            override fun clear() = apply { m.clear() }
            override fun putStringSet(k: String, v: MutableSet<String>?) = this
            override fun putInt(k: String, v: Int) = this
            override fun putLong(k: String, v: Long) = this
            override fun putFloat(k: String, v: Float) = this
            override fun putBoolean(k: String, v: Boolean) = this
        }
        override fun contains(k: String?) = m.containsKey(k)
        override fun getStringSet(k: String?, d: MutableSet<String>?) = d
        override fun getInt(k: String?, d: Int) = d
        override fun getLong(k: String?, d: Long) = d
        override fun getFloat(k: String?, d: Float) = d
        override fun getBoolean(k: String?, d: Boolean) = d
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }
}
