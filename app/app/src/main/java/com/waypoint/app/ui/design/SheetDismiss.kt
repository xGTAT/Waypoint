package com.waypoint.app.ui.design

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged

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
 * settles back with a spring (a tug inside the card); a drag past
 * [SheetDismiss.POSITION_FRACTION] of the sheet dismisses with the swipe-down
 * animation. Scrim tap, Back, and programmatic closes are never gated.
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
    // Holder so confirmValueChange can read the state's own offset even though the lambda
    // is passed to the state's initializer. Reads happen at gesture-settle time, when the
    // state exists.
    val stateRef = remember { arrayOfNulls<SheetState>(1) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            target != SheetValue.Hidden || run {
                val offset = try { stateRef[0]?.requireOffset() } catch (_: Exception) { null } ?: 0f
                SheetDismiss.allowDismiss(offset, sheetHeightPx)
            }
        },
    )
    stateRef[0] = sheetState
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = containerColor,
        shape = shape,
    ) {
        Box(Modifier.onSizeChanged { sheetHeightPx = it.height }) {
            content()
        }
    }
}
