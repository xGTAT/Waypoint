package com.waypoint.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * The page colour for the two screens that hold content, Today and Week.
 *
 * Both resolve to the theme's own [ColorScheme.surface], which is the colour the bottom
 * navigation bar paints, so the page and the bar under it are one colour: #FAF6F0 in light,
 * #000000 in dark. Event rows sit flat on the page, at the same colour, in both modes.
 *
 * Places and Settings are deliberately not built on these tokens: their cards stay cream
 * (#F3ECE1, surfaceContainer) and were asked to be left alone.
 *
 * History: this used to be surfaceContainer with a raised step above it, first from a raw
 * 0xFF0D0D0D constant and then from the sheet/raised pair. Both left the page a different
 * colour from the bar above it, which he reported twice.
 */
object WpSurfaces {
    /** The page colour, and the colour the navigation bar paints. */
    fun page(scheme: ColorScheme): Color = scheme.surface

    fun sheet(scheme: ColorScheme): Color = page(scheme)

    /** Rows sit flat on the page: one colour, no lighter card floating on it. */
    fun raised(scheme: ColorScheme): Color = page(scheme)

    /** The theme is dark when the background it paints is dark. */
    fun isDark(scheme: ColorScheme): Boolean = scheme.background.luminance() < 0.5f

    @Composable fun page(): Color = page(MaterialTheme.colorScheme)
    @Composable fun sheet(): Color = sheet(MaterialTheme.colorScheme)
    @Composable fun raised(): Color = raised(MaterialTheme.colorScheme)
}
