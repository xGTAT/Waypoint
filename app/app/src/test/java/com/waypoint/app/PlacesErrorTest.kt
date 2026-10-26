package com.waypoint.app.ui.screens.places

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlacesErrorTest {
    @Test fun laterReloadKeepsDeleteFailure() { assertEquals(DELETE_FAILED, keepDeleteFailure(DELETE_FAILED, null)) }
    @Test fun newFailureWins() { assertEquals(DELETE_FAILED, keepDeleteFailure(null, DELETE_FAILED)) }
    @Test fun otherErrorsAreClearedOnReload() { assertNull(keepDeleteFailure("Could not load.", null)) }
}
