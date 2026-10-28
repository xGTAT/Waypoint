package com.waypoint.app.ui.screens.home

import com.waypoint.app.ui.screens.home.components.HomeShapeCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeShapeKeyTest {
    @Test fun keyKeepsThePrefixAndCarriesTheLayoutVersion() {
        val k = HomeShapeCache.keyOf("a", 360, 1.0f, 2.6f)
        assertTrue(k.startsWith("home_shape_"))
        assertEquals("home_shape_${HomeShapeCache.LAYOUT}_a_360_1.0_2.6", k)
    }

    @Test fun aHeightRememberedBeforeTheCompactCardIsNotReused() {
        assertNotEquals("home_shape_a_360_1.0_2.6", HomeShapeCache.keyOf("a", 360, 1.0f, 2.6f))
    }
}
