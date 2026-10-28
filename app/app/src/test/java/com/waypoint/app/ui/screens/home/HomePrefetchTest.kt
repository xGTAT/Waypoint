package com.waypoint.app.ui.screens.home

import com.waypoint.app.data.model.CalendarEventDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomePrefetchTest {
    private val events = emptyList<CalendarEventDto>()
    private lateinit var testScope: TestScope
    private var now = 0L

    @Before fun setUp() {
        testScope = TestScope(StandardTestDispatcher())
        HomePrefetch.scope = testScope
        HomePrefetch.clock = { now }
        HomePrefetch.clear()
    }

    @After fun tearDown() { HomePrefetch.clear() }

    @Test fun resultIsReusedOnce() = testScope.runTest {
        var calls = 0
        HomePrefetch.start("u1", false) { calls++; events }
        advanceUntilIdle()
        val d = HomePrefetch.consume("u1")
        assertNotNull(d)
        assertEquals(events, d!!.await().getOrThrow())
        assertEquals(1, calls)
        // Refresh / later load: nothing left to reuse, and no second prefetch starts.
        assertNull(HomePrefetch.consume("u1"))
        HomePrefetch.start("u1", false) { calls++; events }
        advanceUntilIdle()
        assertEquals(1, calls)
    }

    @Test fun errorIsPreserved() = testScope.runTest {
        val boom = IllegalStateException("boom")
        HomePrefetch.start("u1", false) { throw boom }
        advanceUntilIdle()
        val r = HomePrefetch.consume("u1")!!.await()
        assertTrue(r.isFailure)
        assertEquals(boom.javaClass, r.exceptionOrNull()!!.javaClass)
        assertEquals(boom.message, r.exceptionOrNull()!!.message)
    }

    @Test fun fixtureSkipsPrefetch() = testScope.runTest {
        var calls = 0
        HomePrefetch.start("u1", true) { calls++; events }
        advanceUntilIdle()
        assertEquals(0, calls)
        assertNull(HomePrefetch.consume("u1"))
    }

    @Test fun timeoutIsKeptAsFailure() = testScope.runTest {
        val never = CompletableDeferred<List<CalendarEventDto>>()
        HomePrefetch.start("u1", false) { never.await() }
        advanceUntilIdle()  // virtual time passes the 20s limit
        val r = HomePrefetch.consume("u1")!!.await()
        assertTrue(r.exceptionOrNull() is kotlinx.coroutines.TimeoutCancellationException)
    }

    @Test fun otherAccountOrStaleIsAMiss() = testScope.runTest {
        HomePrefetch.start("u1", false) { events }
        advanceUntilIdle()
        assertNull(HomePrefetch.consume("u2"))
        HomePrefetch.clear()
        HomePrefetch.start("u1", false) { events }
        advanceUntilIdle()
        now = HomePrefetch.MAX_AGE_MS + 1
        assertNull(HomePrefetch.consume("u1"))
    }

    @Test fun clearDropsResult() = testScope.runTest {
        HomePrefetch.start("u1", false) { events }
        advanceUntilIdle()
        HomePrefetch.clear()
        assertNull(HomePrefetch.consume("u1"))
    }
}
