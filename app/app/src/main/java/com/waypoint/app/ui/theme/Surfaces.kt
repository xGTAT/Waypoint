package com.waypoint.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * The app's two surface levels, in one place.
 *
 * A screen sits on [sheet]; anything raised above it - event rows, cards - sits on [raised].
 * Both come from the theme's container tokens instead of a raw hex, and the step between them
 * follows Material 3 tonal elevation: raised is LIGHTER than the sheet in dark mode (a higher
 * surface catches more light, so it reads as lifted) and slightly deeper in light mode.
 *
 * The Today screen used to do neither: the sheet was a raw 0xFF0D0D0D and the event rows used
 * colorScheme.background, which is pure black in dark mode. The card was therefore darker than
 * the sheet it sat on and read as punched out rather than raised.
 */
object WpSurfaces {
    fun sheet(scheme: ColorScheme): Color = scheme.surfaceContainer
    fun raised(scheme: ColorScheme): Color = scheme.surfaceContainerHigh

    @Composable fun sheet(): Color = sheet(MaterialTheme.colorScheme)
    @Composable fun raised(): Color = raised(MaterialTheme.colorScheme)
}
