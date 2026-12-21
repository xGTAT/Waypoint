package com.waypoint.app.ui.screens.home

import java.time.Duration
import java.time.OffsetDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugRouteFixtureVariantsTest {
    private val now = 1_800_000_000_000L

    // The fixture's own titles (see DebugRouteFixture). Believable on purpose: a screenshot of
    // this fixture must not read as test data, so the assertions follow the names it draws.
    private val firstTitle = "Morning standup"
    private val secondTitle = "Client call"

    @Test fun defaultsKeepTheShortTitlesAndFreshPlans() {
        val d = DebugRouteFixture.build("multi", now)
        assertEquals(firstTitle, d.events[0].title)
        assertEquals(secondTitle, d.events[1].title)
        val checked = OffsetDateTime.parse(d.first!!.computedAt).toInstant().toEpochMilli()
        assertEquals(now, checked)
    }

    @Test fun longTitleHasExactlyTheRequestedLengthAndKeepsTheRealTitle() {
        val d = DebugRouteFixture.build("many", now, DebugRouteFixture.Opts(titleLen = 120))
        d.events.forEach { assertEquals(120, it.title!!.length) }
        assertTrue(d.events[0].title!!.startsWith(firstTitle))
        assertEquals(d.events[1].title, d.later[0].title)   // the later plan carries the same long title
    }

    @Test fun titleLengthShorterThanTheBaseChangesNothing() {
        assertEquals(firstTitle, DebugRouteFixture.longTitle(firstTitle, 5))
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
