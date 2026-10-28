package com.waypoint.app.ui.screens.home

import java.time.Duration
import java.time.OffsetDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugRouteFixtureVariantsTest {
    private val now = 1_800_000_000_000L

    @Test fun defaultsKeepTheShortTitlesAndFreshPlans() {
        val d = DebugRouteFixture.build("multi", now)
        assertEquals("[WP-TEST] First", d.events[0].title)
        assertEquals("[WP-TEST] Later 1", d.events[1].title)
        val checked = OffsetDateTime.parse(d.first!!.computedAt).toInstant().toEpochMilli()
        assertEquals(now, checked)
    }

    @Test fun longTitleHasExactlyTheRequestedLengthAndKeepsTheTestPrefix() {
        val d = DebugRouteFixture.build("many", now, DebugRouteFixture.Opts(titleLen = 120))
        d.events.forEach { assertEquals(120, it.title!!.length) }
        assertTrue(d.events[0].title!!.startsWith("[WP-TEST] First"))
        assertEquals(d.events[1].title, d.later[0].title)   // the later plan carries the same long title
    }

    @Test fun titleLengthShorterThanTheBaseChangesNothing() {
        assertEquals("[WP-TEST] First", DebugRouteFixture.longTitle("[WP-TEST] First", 5))
    }

    @Test fun staleMinutesBackDateEveryPlan() {
        val d = DebugRouteFixture.build("multi", now, DebugRouteFixture.Opts(staleMin = 25))
        val plans = listOf(d.first!!) + d.later.map { (it.state as LeavePlanState.Live).plan }
        plans.forEach {
            val age = Duration.ofMillis(now - OffsetDateTime.parse(it.computedAt).toInstant().toEpochMilli()).toMinutes()
            assertEquals(25L, age)
        }
    }
}
