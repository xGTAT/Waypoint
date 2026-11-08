package com.waypoint.app.ui.screens.home.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Geometry shared by the loaded Home screen and its skeleton, so the two cannot drift apart. */
object HomeLayout {
    const val HANDLE_ROW_DP = 48
    const val HANDLE_WIDTH_DP = 40
    const val HANDLE_HEIGHT_DP = 4
    const val SHEET_CORNER_DP = 24

    /** Distance from the top of the content area to the top of the sheet, in dp. */
    fun sheetStart(screenHeightDp: Int): Float = (screenHeightDp - 480f).coerceIn(260f, 560f)

    /** Follows the app theme (not the system flag) so previews and the device agree. */
    @androidx.compose.runtime.Composable
    fun sheetColor(): Color =
        if (androidx.compose.material3.MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF0D0D0D) else Color(0xFFFAF6F0)
}
