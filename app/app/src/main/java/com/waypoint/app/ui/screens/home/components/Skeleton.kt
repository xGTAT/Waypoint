package com.waypoint.app.ui.screens.home.components

import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
            .background(androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = (if (androidx.compose.material3.MaterialTheme.colorScheme.surface.luminance() < 0.5f) 0.20f else 0.10f) * alphaScale), RoundedCornerShape(corner))
    )
}

/** Placeholder bar of a fraction of the width. */
@Composable
fun SkeletonBar(width: Float, height: Dp, modifier: Modifier = Modifier) {
    SkeletonBlock(modifier.fillMaxWidth(width).height(height))
}

/** A bar as tall as one line of [style] at the current font scale: the text is drawn transparent and the block fills its box. */
@Composable
private fun SkeletonTextBar(width: Float, text: String, style: androidx.compose.ui.text.TextStyle) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(width)) {
        SkeletonBlock(Modifier.matchParentSize().padding(vertical = 2.dp), corner = 6.dp)
        androidx.compose.material3.Text(text, style = style, color = Color.Transparent, maxLines = 1)
    }
}

/** Today first-load layout, same structure as the loaded screen: map area on top, rounded sheet below with date, title, two header buttons and the first card. */
@Composable
fun HomeSkeleton(shape: HomeShape? = null) {
    val sheetStart = HomeLayout.sheetStart(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp)
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
        SkeletonBlock(Modifier.fillMaxWidth().height(sheetStart.dp), corner = 0.dp, alphaScale = 0.6f)
        androidx.compose.material3.Surface(
            Modifier.fillMaxWidth().weight(1f),
            color = HomeLayout.sheetColor(),
            shape = RoundedCornerShape(topStart = HomeLayout.SHEET_CORNER_DP.dp, topEnd = HomeLayout.SHEET_CORNER_DP.dp),
        ) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(HomeLayout.HANDLE_ROW_DP.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.width(HomeLayout.HANDLE_WIDTH_DP.dp).height(HomeLayout.HANDLE_HEIGHT_DP.dp)
                            .background(androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f), RoundedCornerShape(2.dp)),
                    )
                }
                // Same paddings as ScreenHeader, the banner card, SectionHeader and event rows on the loaded screen.
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.Top,
                ) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        // Invisible text in the real styles sizes each bar, so heights follow the system font scale like the loaded header.
                        SkeletonTextBar(0.3f, "KICKER", com.waypoint.app.ui.design.WpType.kicker)
                        SkeletonTextBar(0.3f, "Title", com.waypoint.app.ui.design.WpType.title)
                    }
                    androidx.compose.foundation.layout.Box(Modifier.size(48.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { SkeletonBlock(Modifier.size(24.dp), corner = 12.dp) }
                    androidx.compose.foundation.layout.Box(Modifier.size(48.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { SkeletonBlock(Modifier.size(24.dp), corner = 12.dp) }
                }
                // Banner height and event count come from the last real load on this device and account; unknown draws neither.
                val bannerDp = shape?.bannerDp ?: 0f
                if (bannerDp > 0f) SkeletonBlock(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(bannerDp.dp), corner = 12.dp)
                androidx.compose.foundation.layout.Spacer(Modifier.height(20.dp))
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    SkeletonTextBar(0.25f, "Section", com.waypoint.app.ui.design.WpType.section)
                }
                // Same row geometry as the loaded EventRow (56dp time column, 4x52dp accent bar, title, chip-sized line).
                repeat(shape?.events ?: 0) { WeekSkeletonRow() }
            }
        }
    }
}

/** Shows nothing for the first 300 ms so quick loads never flash placeholders; the layout is identical to the loaded screen. */
@Composable
fun DelayedHomeSkeleton(shape: HomeShape? = null) {
    if (rememberAfterDelay()) HomeSkeleton(shape)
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

/** Places list card while loading: Home row and the Add row are always there, so only two rows are shown. Same card, tile and spacing as the loaded card. */
@Composable
fun PlacesListSkeleton() {
    val show = rememberAfterDelay()
    androidx.compose.foundation.layout.Box(Modifier.alpha(if (show) 1f else 0f)) {
        PlacesSkeletonCard { repeat(2) { PlacesSkeletonRow() } }
    }
}

/** Arrive-early card while loading: title and value line, slider track, hint. Persistent cards below stay at their loaded positions. */
@Composable
fun ArriveEarlySkeleton() {
    val show = rememberAfterDelay()
    androidx.compose.foundation.layout.Box(Modifier.alpha(if (show) 1f else 0f)) {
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
    }
}

/** Settings categories loading layout: outlined cards with name, buffer line, delete button and slider. */
@Composable
fun CategoriesSkeleton(knownCount: Int = -1) {
    if (rememberAfterDelay()) {
        // knownCount < 0: unknown, one honest low-height bar. 0: nothing (the empty text follows). N > 0: N cards with the real row geometry.
        if (knownCount < 0) SkeletonBar(0.6f, 20.dp) else if (knownCount > 0) androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(knownCount) {
                androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth(), shape = androidx.compose.material3.MaterialTheme.shapes.large) {
                    androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
                        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SkeletonBlock(Modifier.width(120.dp).height(16.dp), corner = 6.dp)
                                SkeletonBlock(Modifier.width(80.dp).height(12.dp), corner = 6.dp)
                            }
                            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                            SkeletonBlock(Modifier.size(40.dp), corner = 20.dp)
                        }
                        // Same 48dp row the loaded slider takes, so the stack height matches the loaded cards.
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = androidx.compose.ui.Alignment.CenterStart) { SkeletonBar(1f, 8.dp) }
                    }
                }
            }
        }
    }
}

/**
 * One Week event placeholder with the same layout as EventRow. Each bar sits on an invisible Text with the loaded text style, so line heights
 * and the time column width follow the user's font size (a fixed dp bar did not, which shifted the stem and the row pitch). [time] is the row's
 * real time text when known (the width of "HH:mm" differs by digits), and [placed] picks the second line: true is the pin line, anything else
 * the "Where is this?" chip, the taller of the two. Unknown rows use the chip line, so a generic skeleton is approximate.
 */
@Composable
fun WeekSkeletonRow(time: String = "00:00", placed: Boolean? = null) {
    val clear = Color.Transparent
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.Top,
    ) {
        androidx.compose.foundation.layout.Box(Modifier.widthIn(min = 56.dp).padding(top = 2.dp)) {
            SkeletonBlock(Modifier.matchParentSize().padding(vertical = 2.dp), corner = 4.dp)
            androidx.compose.material3.Text(time, style = com.waypoint.app.ui.design.WpType.time, color = clear, maxLines = 1, softWrap = false)
        }
        SkeletonBlock(Modifier.width(4.dp).height(52.dp), corner = 2.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(0.5f)) {
                SkeletonBlock(Modifier.matchParentSize().padding(vertical = 2.dp), corner = 6.dp)
                androidx.compose.material3.Text("Event", style = com.waypoint.app.ui.design.WpType.rowTitle, color = clear, maxLines = 1)
            }
            Spacer(Modifier.height(6.dp))
            if (placed == true) androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Spacer(Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(0.6f)) {
                    SkeletonBlock(Modifier.matchParentSize().padding(vertical = 2.dp), corner = 6.dp)
                    androidx.compose.material3.Text("Place", style = com.waypoint.app.ui.design.WpType.rowSub, color = clear, maxLines = 1)
                }
            } else androidx.compose.foundation.layout.Box(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max)) {
                SkeletonBlock(Modifier.matchParentSize(), corner = 50.dp)
                androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Spacer(Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                    androidx.compose.material3.Text("Where is this?", style = com.waypoint.app.ui.design.WpType.rowSub.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = clear, maxLines = 1)
                }
            }
        }
    }
}

/** Week loading list: the rows of the last real load of today when known, otherwise three generic rows (approximate, not a parity claim). */
@Composable
fun WeekSkeleton(shape: com.waypoint.app.ui.screens.schedule.WeekShape? = null) {
    val show = rememberAfterDelay()
    Column(Modifier.then(hiddenUntil(show))) {
        if (shape == null) repeat(3) { WeekSkeletonRow() } else shape.rows.forEach { WeekSkeletonRow(it.time, it.placed) }
    }
}
