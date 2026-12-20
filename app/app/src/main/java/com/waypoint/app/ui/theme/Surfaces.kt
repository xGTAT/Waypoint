package com.waypoint.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * The app's two surface levels, in one place.
 *
 * A screen sits on [sheet]; anything that would be raised above it - event rows, cards - asks
 * for [raised]. Both are derived from the theme's container tokens, never a raw hex.
 *
 * In dark mode the two levels are the same colour on purpose. The user wants one dark screen:
 * event rows read as part of the Today panel, not as lighter grey cards floating on it. So
 * [raised] resolves to the sheet's own token and the rows are flat.
 *
 * In light mode the step is kept: [raised] is one container step deeper than the sheet, which
 * is what the screen already looked like and what he asked to leave alone.
 *
 * The Today screen used to do neither: the sheet was a raw 0xFF0D0D0D and the event rows used
 * colorScheme.background, which is pure black in dark mode, so the rows were darker than the
 * panel they sat on and read as punched out of it.
 */
object WpSurfaces {
    fun sheet(scheme: ColorScheme): Color = scheme.surfaceContainer

    fun raised(scheme: ColorScheme): Color =
        if (isDark(scheme)) sheet(scheme) else scheme.surfaceContainerHigh

    /** The theme is dark when the background it paints is dark. */
    fun isDark(scheme: ColorScheme): Boolean = scheme.background.luminance() < 0.5f

    @Composable fun sheet(): Color = sheet(MaterialTheme.colorScheme)
    @Composable fun raised(): Color = raised(MaterialTheme.colorScheme)
}
