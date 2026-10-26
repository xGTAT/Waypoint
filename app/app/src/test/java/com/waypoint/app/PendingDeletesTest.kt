package com.waypoint.app.ui.screens.places

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

class PendingDeletesTest {
    private val sent = Collections.synchronizedList(mutableListOf<String>())
    private val done = Collections.synchronizedList(mutableListOf<Pair<String, Throwable?>>())
    private fun make(scope: CoroutineScope, ms: Long = 80, fail: Boolean = false, gate: CompletableDeferred<Unit>? = null) =
        PendingDeletes(scope, ms, { id -> gate?.await(); if (fail) error("nope"); sent.add(id) }, { id, e -> done.add(id to e) })

    @Test fun undoBeforeDelayNeverSendsRequest() = runBlocking {
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val p = make(s)
        p.schedule("a")
        assertEquals(setOf("a"), p.ids.value)
        assertTrue(p.undo("a"))
        delay(250)
        assertTrue(sent.isEmpty()); assertTrue(p.ids.value.isEmpty()); assertTrue(done.isEmpty())
        s.cancel()
    }

    @Test fun cancelAllDropsUnstartedDeletesAndSendsNothing() = runBlocking {
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val p = make(s)
        p.schedule("a"); p.schedule("b")
        p.cancelAll()
        assertTrue(p.ids.value.isEmpty())
        delay(250)
        assertTrue(sent.isEmpty()); assertTrue(done.isEmpty())
        s.cancel()
    }

    @Test fun cancelAllKeepsAlreadyStartedDelete() = runBlocking {
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val gate = CompletableDeferred<Unit>()
        val p = make(s, 30, false, gate)
        p.schedule("a")
        delay(150)
        p.cancelAll()
        assertTrue(p.started.value.contains("a"))
        gate.complete(Unit)
        delay(150)
        assertEquals(listOf("a"), sent.toList())
        s.cancel()
    }

    @Test fun placeQueueFailureIsTakenOnce() {
        PlaceDeleteQueue.failure = "x"
        assertEquals("x", PlaceDeleteQueue.takeFailure())
        assertNull(PlaceDeleteQueue.takeFailure())
        PlaceDeleteQueue.failure = "y"
        PlaceDeleteQueue.onSignOut()
        assertNull(PlaceDeleteQueue.takeFailure())
    }

    @Test fun deleteIsSentOnceAfterDelay() = runBlocking {
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val p = make(s)
        p.schedule("a"); p.schedule("a")
        delay(300)
        assertEquals(listOf("a"), sent.toList()); assertTrue(p.ids.value.isEmpty())
        assertEquals(1, done.size); assertNull(done[0].second)
        s.cancel()
    }

    @Test fun failureRollsBackAndReportsError() = runBlocking {
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val p = make(s, fail = true)
        p.schedule("a")
        delay(300)
        assertTrue(p.ids.value.isEmpty()); assertEquals(1, done.size); assertNotNull(done[0].second)
        s.cancel()
    }

    @Test fun repeatedDeletesAreIndependent() = runBlocking {
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val p = make(s)
        p.schedule("a"); p.schedule("b")
        assertTrue(p.undo("a"))
        delay(300)
        assertEquals(listOf("b"), sent.toList())
        s.cancel()
    }

    @Test fun undoAfterRequestStartedIsRefused() = runBlocking {
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val gate = CompletableDeferred<Unit>()
        val p = make(s, ms = 30, gate = gate)
        p.schedule("a")
        delay(200)
        assertFalse(p.undo("a"))
        gate.complete(Unit)
        delay(150)
        assertEquals(listOf("a"), sent.toList())
        s.cancel()
    }

    @Test fun leavingScreenBeforeDelayLeavesPlaceUndeleted() = runBlocking {
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val p = make(s, ms = 200)
        p.schedule("a")
        s.cancel()
        delay(400)
        assertTrue(sent.isEmpty())
    }

    @Test fun deleteKeepsOriginalDeadlineWhenScreenOwnerIsGone() = runBlocking {
        val screen = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val process = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val p = make(process, ms = 400)
        p.schedule("a")
        screen.cancel()
        delay(150)
        assertTrue(sent.isEmpty()); assertEquals(setOf("a"), p.ids.value)
        assertTrue("undo still works after the screen left", p.undo("a"))
        p.schedule("b")
        delay(150)
        assertTrue(sent.isEmpty())
        delay(500)
        assertEquals(listOf("b"), sent.toList())
        process.cancel()
    }
    @Test fun startedIdsExposeWhenUndoIsNoLongerOffered() = runBlocking {
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val gate = CompletableDeferred<Unit>()
        val p = make(s, ms = 30, gate = gate)
        p.schedule("a")
        assertTrue(p.started.value.isEmpty())
        delay(200)
        assertEquals(setOf("a"), p.started.value)
        gate.complete(Unit); delay(150)
        assertTrue(p.started.value.isEmpty())
        s.cancel()
    }
}