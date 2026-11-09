package com.waypoint.app.ui.design

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetDismissTest {

    @Test
    fun `a small slow drag does not dismiss`() {
        assertFalse(SheetDismiss.allowDismiss(offsetPx = 60f, sheetHeightPx = 1000, velocityPxPerSec = 100f))
    }

    @Test
    fun `a drag past the fraction dismisses`() {
        assertTrue(SheetDismiss.allowDismiss(offsetPx = 400f, sheetHeightPx = 1000, velocityPxPerSec = 0f))
    }

    @Test
    fun `a drag just under the fraction does not dismiss`() {
        assertFalse(SheetDismiss.allowDismiss(offsetPx = 340f, sheetHeightPx = 1000, velocityPxPerSec = 0f))
    }

    @Test
    fun `a hard downward fling dismisses from a small drag`() {
        assertTrue(SheetDismiss.allowDismiss(offsetPx = 50f, sheetHeightPx = 1000, velocityPxPerSec = 3000f))
    }

    @Test
    fun `an upward fling never dismisses`() {
        assertFalse(SheetDismiss.allowDismiss(offsetPx = 50f, sheetHeightPx = 1000, velocityPxPerSec = -5000f))
    }

    @Test
    fun `an unknown sheet height still allows a hard fling`() {
        assertTrue(SheetDismiss.allowDismiss(offsetPx = 0f, sheetHeightPx = 0, velocityPxPerSec = 3000f))
    }

    @Test
    fun `an unknown sheet height blocks positional dismissal`() {
        assertFalse(SheetDismiss.allowDismiss(offsetPx = 500f, sheetHeightPx = 0, velocityPxPerSec = 0f))
    }
}
