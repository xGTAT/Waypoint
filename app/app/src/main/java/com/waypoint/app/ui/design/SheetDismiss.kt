package com.waypoint.app.ui.design

/**
 * Decides whether a swipe-down on a bottom sheet is strong enough to dismiss it.
 *
 * UX basis: a bottom sheet that vanishes on any light downward brush loses transient
 * state the user was still editing, and swipe-down is easy to trigger accidentally
 * (Nielsen Norman Group, "Bottom Sheets: Definition and UX Guidelines"; Material
 * confirmation patterns). So a small drag only tugs the sheet and it springs back.
 * Dismissal requires intent: the sheet dragged past [POSITION_FRACTION] of its own
 * height, or a fast downward fling past [FLING_VELOCITY_PX_S] px/s. Non-gesture exits
 * (scrim tap, Back, close actions) are never gated, per Material guidance to always
 * keep a non-gesture way out.
 */
object SheetDismiss {
    /** Fraction of the sheet's own height it must be dragged down before release dismisses it. */
    const val POSITION_FRACTION = 0.35f

    /** Downward fling speed (px/s) that dismisses even from a small drag. */
    const val FLING_VELOCITY_PX_S = 2200f

    fun allowDismiss(offsetPx: Float, sheetHeightPx: Int, velocityPxPerSec: Float): Boolean =
        velocityPxPerSec > FLING_VELOCITY_PX_S ||
            (sheetHeightPx > 0 && offsetPx > sheetHeightPx * POSITION_FRACTION)
}
