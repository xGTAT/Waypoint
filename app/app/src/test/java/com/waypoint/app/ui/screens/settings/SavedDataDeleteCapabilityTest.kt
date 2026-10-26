package com.waypoint.app.ui.screens.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedDataDeleteCapabilityTest {
    @Test fun capabilityIsOff() = assertFalse(SavedDataDeleteCapability.AVAILABLE)
    @Test fun needsExactPhrase() {
        assertFalse(SavedDataDeleteCapability.canConfirm(""))
        assertFalse(SavedDataDeleteCapability.canConfirm("delete saved data"))
        assertTrue(SavedDataDeleteCapability.canConfirm(" DELETE SAVED DATA "))
    }
}
