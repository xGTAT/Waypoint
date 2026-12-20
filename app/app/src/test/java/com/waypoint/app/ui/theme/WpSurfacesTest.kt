package com.waypoint.app.ui.theme

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Today sheet and the event rows are two surface levels, and the step between them follows
 * Material 3 tonal elevation: raised is lighter than the sheet in dark mode, deeper in light.
 * The bug this pins: the sheet was a raw #0D0D0D and the rows used colorScheme.background
 * (pure black in dark), so the card was darker than the surface it sat on.
 */
class WpSurfacesTest {

    @Test
    fun in_dark_mode_the_raised_card_is_lighter_than_the_sheet() {
        val s = WaypointDarkColorScheme
        assertTrue(
            "raised ${WpSurfaces.raised(s)} must be lighter than the sheet ${WpSurfaces.sheet(s)}",
            WpSurfaces.raised(s).luminance() > WpSurfaces.sheet(s).luminance(),
        )
    }

    @Test
    fun in_light_mode_the_two_levels_differ() {
        val s = WaypointLightColorScheme
        assertNotEquals(WpSurfaces.sheet(s), WpSurfaces.raised(s))
    }

    @Test
    fun the_sheet_is_never_the_dark_background() {
        // If the sheet were colorScheme.background, a raised card could not be lighter than it
        // without also being lighter than the whole screen.
        assertNotEquals(WpSurfaces.sheet(WaypointDarkColorScheme), WaypointDarkColorScheme.background)
    }

    @Test
    fun neither_level_is_a_raw_black_or_white() {
        for (s in listOf(WaypointDarkColorScheme, WaypointLightColorScheme)) {
            for (c in listOf(WpSurfaces.sheet(s), WpSurfaces.raised(s))) {
                assertTrue("$c must not be pure black or pure white", c.luminance() > 0.0f && c.luminance() < 1.0f)
            }
        }
    }
}
