package com.waypoint.app.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waypoint.app.ui.design.WpEase
import com.waypoint.app.ui.design.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Times in seconds from the start of the entrance. The revised reverse-exit, centred-pop sequence. */
internal object SplashTimeline {
    const val ENTRANCE_STAGGER = 0.1f
    const val ENTRANCE_MS = 0.28f
    const val EXIT_START = 1.15f
    const val EXIT_STAGGER = 0.045f
    const val EXIT_MS = 0.16f
    const val CENTER_START = 1.6f
    const val CENTER_MS = 0.34f
    /** The dot detaches 2.08 s in. The geometry below starts its own clock at 1.4 s, hence the 0.68 s shift. */
    const val POP_SHIFT = 0.68f
    const val SETTLED = 3.14f
    /** The settled pose plus a short rest, then the app moves on. */
    const val FINAL = 3.5f
}

private fun ease(x: Float): Float = WpEase.transform(x.coerceIn(0f, 1f))

private data class WpPoint(val x: Float, val y: Float)
private data class WpCapsule(val a: WpPoint, val b: WpPoint, val radius: Float)
private data class WpGeometry(val body: List<WpCapsule>, val fragment: WpCapsule)

private fun smoother(z: Float): Float {
    val t = z.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}

/** Mark geometry in the 256 unit design grid. Same maths as the approved motion source. */
private fun waypointGeometry(elapsed: Float): WpGeometry {
    val t = elapsed - 1.4f
    val u: Float
    val dy: Float
    val recoil: Float
    when {
        t < 0f -> { u = 0f; dy = 0f; recoil = 0f }
        t < .18f -> { val q = smoother(t / .18f); u = 0f; dy = -3f * q; recoil = -2f * q }
        t < .54f -> { val q = (t - .18f) / .36f; u = smoother(q); dy = -3f - 9f * sin(q * PI.toFloat() / 2f); recoil = 8f * sin(q * PI.toFloat()) }
        t < .80f -> { val q = (t - .54f) / .26f; u = 1f; dy = -12f + 14f * smoother(q); recoil = -3f * sin(q * PI.toFloat()) }
        t < 1.06f -> { val q = (t - .80f) / .26f; u = 1f; dy = 2f * (1f - smoother(q)); recoil = 1.1f * sin(q * PI.toFloat()) }
        else -> { u = 1f; dy = 0f; recoil = 0f }
    }
    val p = listOf(
        WpPoint(52f + recoil, 104f + .85f * recoil), WpPoint(80f + .12f * recoil, 188f + .12f * recoil),
        WpPoint(128f, 92f), WpPoint(176f, 188f), WpPoint(204f, 104f),
    )
    return WpGeometry(
        p.zipWithNext { a, b -> WpCapsule(a, b, 14.5f) },
        WpCapsule(WpPoint(36f, 56f + dy), WpPoint(52f - 16f * u, 104f - 48f * u + dy), 14.5f + 1.5f * u),
    )
}

// Design grid to dp. The reference video draws the mark at 0.88 of its grid next to 180 px text, which is 48 sp text here.
private const val UNIT_DP = 0.88f * 48f / 180f
private const val ORIGIN_X = 16f
private const val ORIGIN_Y = 24f
private const val MARK_W_UNITS = 236f - ORIGIN_X
private const val MARK_H_UNITS = 206f - ORIGIN_Y
private const val CENTER_X = 128.75f
private const val CENTER_Y = 121.25f
private const val BASELINE_UNITS = 188f - ORIGIN_Y
private const val REST = "aypoint"

@Composable
fun SplashScreen(
    isLoggedIn: Boolean,
    onNavigateToHome: () -> Unit,
    onNavigateToLogin: () -> Unit,
) {
    val reduced = rememberReducedMotion()
    val clock = remember { Animatable(if (reduced) SplashTimeline.FINAL else 0f) }
    LaunchedEffect(Unit) {
        if (reduced) {
            // Motion is off: show the settled mark, then go.
            delay(300)
        } else {
            clock.animateTo(SplashTimeline.FINAL, tween((SplashTimeline.FINAL * 1000).toInt(), easing = LinearEasing))
        }
        if (isLoggedIn) onNavigateToHome() else onNavigateToLogin()
    }
    SplashContent { clock.value }
}

/** The settled pose, for previews and tests. */
@Composable
internal fun SplashContent(@Suppress("UNUSED_PARAMETER") alphas: List<Float>) {
    SplashContent { SplashTimeline.FINAL }
}

@Composable
internal fun SplashContent(tSeconds: () -> Float) {
    val background = MaterialTheme.colorScheme.background
    // Pure black on the light screen, #F2F2F2 on the black one.
    val ink = if (background.luminance() < 0.5f) Color(0xFFF2F2F2) else Color(0xFF000000)
    val density = LocalDensity.current
    var containerCenter by remember { mutableStateOf(Offset.Zero) }
    var markOrigin by remember { mutableStateOf(Offset.Zero) }
    val baselinePx = with(density) { (BASELINE_UNITS * UNIT_DP).dp.roundToPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .onGloballyPositioned { containerCenter = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) },
        contentAlignment = Alignment.Center,
    ) {
        Row {
            Spacer(Modifier.width((ORIGIN_X * 0.88f * 48f / 180f).dp))
            Canvas(
                Modifier
                    .size((MARK_W_UNITS * UNIT_DP).dp, (MARK_H_UNITS * UNIT_DP).dp)
                    .alignBy { baselinePx }
                    .onGloballyPositioned { markOrigin = it.positionInRoot() },
            ) {
                val t = tSeconds()
                val u = UNIT_DP.dp.toPx()
                val wa = ease(t / SplashTimeline.ENTRANCE_MS)
                val rise = (1f - wa) * 10.dp.toPx()
                val center = ease((t - SplashTimeline.CENTER_START) / SplashTimeline.CENTER_MS)
                val designCenter = Offset((CENTER_X - ORIGIN_X) * u, (CENTER_Y - ORIGIN_Y) * u)
                val shift = (containerCenter - (markOrigin + designCenter)) * center
                val color = ink.copy(alpha = wa)
                fun at(p: WpPoint) = Offset((p.x - ORIGIN_X) * u + shift.x, (p.y - ORIGIN_Y) * u + rise + shift.y)
                fun capsule(c: WpCapsule) {
                    val a = at(c.a)
                    val b = at(c.b)
                    if (hypot(a.x - b.x, a.y - b.y) < 0.5f) drawCircle(color, c.radius * u, a)
                    else drawLine(color, a, b, strokeWidth = 2f * c.radius * u, cap = StrokeCap.Round)
                }
                val g = waypointGeometry(t - SplashTimeline.POP_SHIFT)
                g.body.forEach { capsule(it) }
                capsule(g.fragment)
                drawCircle(color, 16f * u, at(WpPoint(220f, 56f)))
            }
            // Space between the mark's right edge and the first letter.
            Spacer(Modifier.width(((225f * 0.88f + 22f - 236f * 0.88f) * 48f / 180f).dp))
            REST.forEachIndexed { index, ch ->
                val j = index + 1
                Text(
                    text = ch.toString(),
                    color = ink,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier
                        .alignByBaseline()
                        .graphicsLayer {
                            val t = tSeconds()
                            val a = ease((t - j * SplashTimeline.ENTRANCE_STAGGER) / SplashTimeline.ENTRANCE_MS)
                            val exit = ease((t - (SplashTimeline.EXIT_START + (REST.length - j) * SplashTimeline.EXIT_STAGGER)) / SplashTimeline.EXIT_MS)
                            alpha = a * (1f - exit)
                            translationY = ((1f - a) + exit) * 10.dp.toPx()
                        },
                )
            }
        }
    }
}
