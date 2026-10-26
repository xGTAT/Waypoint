package com.waypoint.app.ui.screens.settings

import com.waypoint.app.ui.screens.settings.createCategoryErrorMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryErrorMessageTest {
    @Test fun networkFailureSaysNoConnection() {
        assertEquals("No connection. Check your internet and try again.", createCategoryErrorMessage(java.io.IOException("x")))
    }

    @Test fun otherFailureIsGenericAndHidesDetail() {
        assertEquals("Could not add the category. Try again in a moment.", createCategoryErrorMessage(IllegalStateException("HTTP 500 secret")))
    }
}
