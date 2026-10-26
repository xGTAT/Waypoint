package com.waypoint.app.ui.screens.home.components

import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Placeholder bar. Pulses gently; static when the user turned animations off. */
@Composable
fun SkeletonBar(width: Float, height: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val reduced = remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val a = if (reduced) 0.6f else rememberInfiniteTransition(label = "sk").animateFloat(
        initialValue = 0.4f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "ska"
    ).value
    Spacer(
        modifier.fillMaxWidth(width).height(height).alpha(a)
            .background(androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
    )
}

/** First-load layout: leave-time panel plus three event rows. Shown only before any content exists. */
@Composable
fun HomeSkeleton() {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SkeletonBar(0.5f, 16.dp)
        SkeletonBar(0.8f, 56.dp)
        SkeletonBar(1f, 72.dp)
        SkeletonBar(1f, 72.dp)
        SkeletonBar(1f, 72.dp)
    }
}

/** Shows nothing for the first 300 ms so quick loads never flash placeholders; the layout is identical to the loaded screen. */
@Composable
fun DelayedHomeSkeleton() {
    var show by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(300)
        show = true
    }
    if (show) HomeSkeleton()
}

/** True once 300 ms have passed, so quick loads never flash placeholders. */
@Composable
fun rememberAfterDelay(): Boolean {
    var show by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(300)
        show = true
    }
    return show
}

fun hiddenUntil(show: Boolean): Modifier = Modifier.alpha(if (show) 1f else 0f)

/** Week and Places loading layout: same row height as loaded content, delayed 300 ms. */
@Composable
fun DelayedListSkeleton(rows: Int = 3) {
    if (rememberAfterDelay()) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(rows) { SkeletonBar(1f, 56.dp) }
        }
    }
}