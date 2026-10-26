package com.waypoint.app.ui.screens.home.components

import androidx.compose.ui.graphics.Color

/** Geometry shared by the loaded Home screen and its skeleton, so the two cannot drift apart. */
object HomeLayout {
    const val HANDLE_ROW_DP = 48
    const val HANDLE_WIDTH_DP = 40
    const val HANDLE_HEIGHT_DP = 4
    const val SHEET_CORNER_DP = 24

    /** Distance from the top of the content area to the top of the sheet, in dp. */
    fun sheetStart(screenHeightDp: Int): Float = (screenHeightDp - 480f).coerceIn(260f, 560f)

    fun sheetColor(dark: Boolean): Color = if (dark) Color(0xFF0D0D0D) else Color(0xFFFAF6F0)
}
