package com.waypoint.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The page colour for Today and Week, pinned to what he asked for twice: the page and the rows
 * on it are the same colour as the bottom navigation bar, in both modes. The bar paints
 * colorScheme.surface, so the page does too: #FAF6F0 in light, #000000 in dark.
 *
 * History: the page used to be surfaceContainer (#F3ECE1) with a raised step (#EDE4D7) in light
 * and #0D0D0D in dark, which left the page a different colour from the bar above it.
 */
class WpSurfacesTest {

    @Test
    fun the_page_is_the_navigation_bar_colour_in_both_modes() {
        for (s in listOf(WaypointLightColorScheme, WaypointDarkColorScheme)) {
            assertEquals("the page must paint the bar's own token", s.surface, WpSurfaces.page(s))
        }
    }

    @Test
    fun rows_are_flat_on_the_page_in_both_modes() {
        for (s in listOf(WaypointLightColorScheme, WaypointDarkColorScheme)) {
            assertEquals(WpSurfaces.page(s), WpSurfaces.sheet(s))
            assertEquals(WpSurfaces.page(s), WpSurfaces.raised(s))
        }
    }

    @Test
    fun the_light_page_is_the_theme_surface_and_the_dark_page_is_black() {
        assertEquals(Color(0xFFFAF6F0), WpSurfaces.page(WaypointLightColorScheme))
        assertEquals(Color(0xFF000000), WpSurfaces.page(WaypointDarkColorScheme))
    }

    @Test
    fun dark_is_recognised_from_the_scheme() {
        assertTrue(WpSurfaces.isDark(WaypointDarkColorScheme))
        assertFalse(WpSurfaces.isDark(WaypointLightColorScheme))
    }
}
