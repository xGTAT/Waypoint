package com.waypoint.app.ui.design
import org.junit.Assert.*
import org.junit.Test
class ModeAvailabilityTest {
    @Test fun bikeAlwaysDisabled() { assertFalse(modeSelectable("bicycle",true));assertFalse(modeSelectable("bicycle",false)) }
    @Test fun metroNeedsCoverage() { assertFalse(modeSelectable("metro",false));assertTrue(modeSelectable("metro",true)) }
    @Test fun supportedModesRemainSelectable() { assertTrue(modeSelectable("car",false));assertTrue(modeSelectable("pedestrian",false));assertTrue(modeSelectable(null,false)) }
}
