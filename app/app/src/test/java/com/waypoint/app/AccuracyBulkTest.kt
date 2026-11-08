package com.waypoint.app

import com.waypoint.app.alerts.*
import com.waypoint.app.ui.design.*
import org.junit.Assert.*
import org.junit.Test

class AccuracyBulkTest {
    @Test fun supportedModesExcludeBetaAndGoogle() {
        assertEquals(listOf("car","bicycle","pedestrian","metro"),travelModes)
        assertEquals("Walking",modeName("pedestrian"))
    }
    @Test fun mapsLinksMatchMode() {
        assertTrue(AlertPolicy.mapsUrl(18.5,73.8,"bicycle")!!.endsWith("travelmode=bicycling"))
        assertTrue(AlertPolicy.mapsUrl(18.5,73.8,"metro")!!.endsWith("travelmode=transit"))
    }
    @Test fun getReadyPrecedesMainAndNotScheduledInPast() {
        val a=StoredAlert("e","Class",2_000_000L,4_000_000L,0,10,30,0,0,null,"home")
        val arms=AlertPolicy.rearmPlan(a,1_000_000L)
        assertEquals(a.leaveAtMs-600_000L,arms.single {it.kind==AlarmKind.READY}.atMs)
        assertTrue(AlertPolicy.rearmPlan(a,1_500_000L).none {it.kind==AlarmKind.READY})
    }
}
