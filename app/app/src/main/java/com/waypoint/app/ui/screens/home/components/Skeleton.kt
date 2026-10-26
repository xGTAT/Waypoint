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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

/** Placeholder block. Pulses gently; static when the user turned animations off. Shape and size come from the caller so it mirrors the loaded element. */
@Composable
fun SkeletonBlock(modifier: Modifier, corner: Dp = 10.dp, alphaScale: Float = 1f) {
    val ctx = LocalContext.current
    val reduced = remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val a = if (reduced) 0.6f else rememberInfiniteTransition(label = "sk").animateFloat(
        initialValue = 0.4f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "ska"
    ).value
    Spacer(
        modifier.alpha(a)
            .background(androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f * alphaScale), RoundedCornerShape(corner))
    )
}

/** Placeholder bar of a fraction of the width. */
@Composable
fun SkeletonBar(width: Float, height: Dp, modifier: Modifier = Modifier) {
    SkeletonBlock(modifier.fillMaxWidth(width).height(height))
}

/** Today first-load layout, same structure as the loaded screen: map area on top, rounded sheet below with date, title, two header buttons and the first card. */
@Composable
fun HomeSkeleton() {
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
        SkeletonBlock(Modifier.fillMaxWidth().weight(0.53f), corner = 0.dp, alphaScale = 0.6f)
        androidx.compose.material3.Surface(
            Modifier.fillMaxWidth().weight(0.47f),
            color = androidx.compose.material3.MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 20.dp)) {
                SkeletonBar(0.3f, 12.dp)
                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    SkeletonBar(0.3f, 28.dp)
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    SkeletonBlock(Modifier.size(32.dp), corner = 16.dp)
                    androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
                    SkeletonBlock(Modifier.size(32.dp), corner = 16.dp)
                }
                androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                SkeletonBlock(Modifier.fillMaxWidth().height(174.dp), corner = 20.dp)
            }
        }
    }
}

/** Shows nothing for the first 300 ms so quick loads never flash placeholders; the layout is identical to the loaded screen. */
@Composable
fun DelayedHomeSkeleton() {
    if (rememberAfterDelay()) HomeSkeleton()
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

/** One Places row: icon tile, two text lines. Same tile and spacing as the loaded row. */
@Composable
private fun PlacesSkeletonRow() {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(48.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        SkeletonBlock(Modifier.size(40.dp), corner = 12.dp)
        androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
        androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkeletonBlock(Modifier.fillMaxWidth(0.4f).height(14.dp), corner = 6.dp)
            SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(12.dp), corner = 6.dp)
        }
    }
}

@Composable
private fun PlacesSkeletonCard(content: @Composable () -> Unit) {
    androidx.compose.material3.Surface(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
    ) { androidx.compose.foundation.layout.Column { content() } }
}

/** Places loading layout: the three cards of the loaded screen (places list, arrive-early slider, alert settings). */
@Composable
fun PlacesSkeleton() {
    if (rememberAfterDelay()) {
        androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PlacesSkeletonCard { repeat(3) { PlacesSkeletonRow() } }
            PlacesSkeletonCard {
                androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SkeletonBar(0.3f, 14.dp)
                        SkeletonBar(0.15f, 14.dp)
                    }
                    SkeletonBar(1f, 8.dp)
                    SkeletonBar(0.5f, 12.dp)
                }
            }
            PlacesSkeletonCard { repeat(3) { PlacesSkeletonRow() } }
        }
    }
}

/** Settings categories loading layout: outlined cards with name, buffer line, delete button and slider. */
@Composable
fun CategoriesSkeleton(cards: Int = 2) {
    if (rememberAfterDelay()) {
        androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(cards) {
                androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth(), shape = androidx.compose.material3.MaterialTheme.shapes.large) {
                    androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
                        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SkeletonBlock(Modifier.width(120.dp).height(16.dp), corner = 6.dp)
                                SkeletonBlock(Modifier.width(80.dp).height(12.dp), corner = 6.dp)
                            }
                            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                            SkeletonBlock(Modifier.size(40.dp), corner = 20.dp)
                        }
                        androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
                        SkeletonBar(1f, 8.dp)
                        androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
