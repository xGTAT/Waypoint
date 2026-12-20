package com.waypoint.app.ui.theme

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two surface levels, pinned to what the user asked for: in dark mode there is exactly one
 * dark - the event rows are the same colour as the Today panel, flat, no lighter grey card. In
 * light mode the deeper step is kept as it was.
 *
 * The bug this replaces: the panel was a raw #0D0D0D and the rows used colorScheme.background
 * (pure black in dark), so the rows were darker than the panel they sat on.
 */
class WpSurfacesTest {

    @Test
    fun in_dark_mode_the_raised_card_is_the_sheet_itself() {
        val s = WaypointDarkColorScheme
        assertEquals(
            "in dark mode the card must be the sheet's own colour, not a lighter step",
            WpSurfaces.sheet(s),
            WpSurfaces.raised(s),
        )
        assertEquals(Color0D0D0D, WpSurfaces.raised(s))
    }

    @Test
    fun in_light_mode_the_two_levels_still_differ() {
        val s = WaypointLightColorScheme
        assertNotEquals(WpSurfaces.sheet(s), WpSurfaces.raised(s))
        assertTrue(
            "the light card is a deeper step below the sheet",
            WpSurfaces.raised(s).luminance() < WpSurfaces.sheet(s).luminance(),
        )
    }

    @Test
    fun the_sheet_is_never_the_dark_background() {
        // Pure black is the map/nav background; the panel sits above it.
        assertNotEquals(WpSurfaces.sheet(WaypointDarkColorScheme), WaypointDarkColorScheme.background)
    }

    @Test
    fun dark_is_recognised_from_the_scheme() {
        assertTrue(WpSurfaces.isDark(WaypointDarkColorScheme))
        assertFalse(WpSurfaces.isDark(WaypointLightColorScheme))
    }

    @Test
    fun neither_level_is_a_raw_black_or_white() {
        for (s in listOf(WaypointDarkColorScheme, WaypointLightColorScheme)) {
            for (c in listOf(WpSurfaces.sheet(s), WpSurfaces.raised(s))) {
                assertTrue("$c must not be pure black or pure white", c.luminance() > 0.0f && c.luminance() < 1.0f)
            }
        }
    }

    private companion object {
        val Color0D0D0D = androidx.compose.ui.graphics.Color(0xFF0D0D0D)
    }
}
