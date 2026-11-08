package com.waypoint.app.ui.design

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp

/** Standard "emphasized decelerate" curve: quick start, soft landing. */
val WpEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)
const val WpFastMs = 180
const val WpMediumMs = 260

/** True when the user turned system animations off (animator duration scale 0). Motion is skipped then. */
@Composable
fun rememberReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val ctx = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

/** Fade and rise by 10 dp when first shown, staggered by [index] (capped so long lists stay quick). */
fun Modifier.enterRise(index: Int = 0): Modifier = composed {
    val reduced = rememberReducedMotion()
    val p = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) p.animateTo(1f, tween(WpMediumMs, delayMillis = minOf(index, 6) * 45, easing = WpEase)) }
    graphicsLayer { alpha = p.value; translationY = (1f - p.value) * 10.dp.toPx() }
}

/** Screen and tab transitions. Both are plain tweens; none when the user turned animations off. */
fun wpEnter(reduced: Boolean) = if (reduced) androidx.compose.animation.EnterTransition.None else
    androidx.compose.animation.fadeIn(tween(WpMediumMs, 40, WpEase)) + androidx.compose.animation.scaleIn(tween(WpMediumMs, 40, WpEase), 0.985f)
fun wpExit(reduced: Boolean) = if (reduced) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut(tween(WpFastMs))

/** Size changes spring (interruptible, retargets mid-flight); jump straight to the end when animations are off. */
fun Modifier.wpContentSize(): Modifier = composed {
    val reduced = rememberReducedMotion()
    animateContentSize(animationSpec = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring())
}
