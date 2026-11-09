package com.waypoint.app.ui.design

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetDismissTest {

    @Test
    fun `a small drag does not dismiss`() {
        assertFalse(SheetDismiss.allowDismiss(offsetPx = 60f, sheetHeightPx = 1000))
    }

    @Test
    fun `a drag past the fraction dismisses`() {
        assertTrue(SheetDismiss.allowDismiss(offsetPx = 400f, sheetHeightPx = 1000))
    }

    @Test
    fun `a drag just under the fraction does not dismiss`() {
        assertFalse(SheetDismiss.allowDismiss(offsetPx = 340f, sheetHeightPx = 1000))
    }

    @Test
    fun `a drag exactly at the fraction does not dismiss`() {
        assertFalse(SheetDismiss.allowDismiss(offsetPx = 350f, sheetHeightPx = 1000))
    }

    @Test
    fun `an unknown sheet height blocks dismissal`() {
        assertFalse(SheetDismiss.allowDismiss(offsetPx = 500f, sheetHeightPx = 0))
    }

    @Test
    fun `zero offset never dismisses`() {
        assertFalse(SheetDismiss.allowDismiss(offsetPx = 0f, sheetHeightPx = 1000))
    }
}
