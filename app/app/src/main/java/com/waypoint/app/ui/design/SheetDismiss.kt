package com.waypoint.app.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Decides whether a swipe-down on a bottom sheet is strong enough to dismiss it.
 *
 * UX basis: a bottom sheet that vanishes on any light downward brush loses transient
 * state the user was still editing, and swipe-down is easy to trigger accidentally
 * (Nielsen Norman Group, "Bottom Sheets: Definition and UX Guidelines"; Material
 * confirmation patterns). So a small drag only tugs the sheet and it springs back.
 * Dismissal requires intent: the sheet dragged past [POSITION_FRACTION] of its own
 * height. Non-gesture exits (scrim tap, Back, close actions) are never gated, per
 * Material guidance to always keep a non-gesture way out.
 *
 * Deliberately positional only: the request was "small motion tugs, big motion
 * dismisses", and a position rule makes dismissal strictly harder and predictable.
 * A fast full swipe still passes the position bar; a short flick never dismisses.
 */
object SheetDismiss {
    /** Fraction of the sheet's own height it must be dragged down before release dismisses it. */
    const val POSITION_FRACTION = 0.35f

    fun allowDismiss(offsetPx: Float, sheetHeightPx: Int): Boolean =
        sheetHeightPx > 0 && offsetPx > sheetHeightPx * POSITION_FRACTION
}

/**
 * A modal bottom sheet whose swipe-down dismissal obeys [SheetDismiss]: a short drag
 * tugs the card and it springs back in place; a drag past
 * [SheetDismiss.POSITION_FRACTION] of the sheet slides it down and out.
 * Scrim tap, Back, and programmatic closes are never gated.
 *
 * The sheet's own gesture handling is disabled and drags are taken on the content
 * instead: gating ModalBottomSheet's confirmValueChange still lets a fast short
 * flick velocity-target Hidden, which reads as an accidental dismiss. Owning the
 * drag makes the tug visible inside the card and keeps dismissal strictly positional.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrictDismissSheet(
    onDismiss: () -> Unit,
    containerColor: Color,
    shape: Shape,
    content: @Composable () -> Unit,
) {
    var sheetHeightPx by remember { mutableIntStateOf(0) }
    val dragOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Material 3 insets only the bottom content by default. Inset the surface
        // itself so long/expanded content cannot grow behind status bars or cutouts.
        modifier = Modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        ),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = containerColor,
        shape = shape,
    ) {
        Box(
            Modifier
                .onSizeChanged { sheetHeightPx = it.height }
                .offset { IntOffset(0, dragOffset.value.roundToInt()) }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            scope.launch { dragOffset.snapTo((dragOffset.value + amount).coerceAtLeast(0f)) }
                        },
                        onDragEnd = {
                            if (SheetDismiss.allowDismiss(dragOffset.value, sheetHeightPx)) {
                                scope.launch {
                                    dragOffset.animateTo(sheetHeightPx.toFloat(), tween(200))
                                    onDismiss()
                                }
                            } else {
                                scope.launch { dragOffset.animateTo(0f, spring()) }
                            }
                        },
                        onDragCancel = {
                            scope.launch { dragOffset.animateTo(0f, spring()) }
                        },
                    )
                },
        ) {
            content()
        }
    }
}
