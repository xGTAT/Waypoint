package com.waypoint.app.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance

/**
 * The settled splash mark - the W with its two floating dots - for use outside the splash
 * (for example as the sign-in logo). Same design grid as the splash animation's final pose,
 * drawn in a 220x182 unit box (the splash's grid minus its 16,24 origin).
 */
@Composable
fun WaypointMark(modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    // Pure black on the light screen, #F2F2F2 on the black one - the splash's own ink rule.
    val ink = if (background.luminance() < 0.5f) Color(0xFFF2F2F2) else Color(0xFF000000)
    Canvas(modifier.aspectRatio(220f / 182f)) {
        val u = size.width / 220f
        fun at(x: Float, y: Float) = Offset((x - 16f) * u, (y - 24f) * u)
        fun capsule(ax: Float, ay: Float, bx: Float, by: Float, r: Float) =
            drawLine(ink, at(ax, ay), at(bx, by), strokeWidth = 2f * r * u, cap = StrokeCap.Round)
        val pts = listOf(52f to 104f, 80f to 188f, 128f to 92f, 176f to 188f, 204f to 104f)
        pts.zipWithNext { a, b -> capsule(a.first, a.second, b.first, b.second, 14.5f) }
        drawCircle(ink, 16f * u, at(36f, 56f))
        drawCircle(ink, 16f * u, at(220f, 56f))
    }
}
