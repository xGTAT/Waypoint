package com.waypoint.app.ui.screens.home.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DarkMapStyleTest {
    @Test fun water_stays_blue_and_parks_stay_green() {
        assertEquals("#14456F", darkFillColor("water"))
        assertEquals("#1B4D28", darkFillColor("park"))
        assertEquals("#1B4D28", darkFillColor("landcover_wood"))
    }
    @Test fun roads_are_distinct_from_the_black_base() {
        assertNotEquals("#000000", darkLineColor("road_minor"))
        assertEquals("#B8863B", darkLineColor("road_motorway"))
        assertEquals("#000000", darkLineColor("road_minor_casing"))
        assertEquals("#1F6AA8", darkLineColor("waterway_river"))
    }
}
