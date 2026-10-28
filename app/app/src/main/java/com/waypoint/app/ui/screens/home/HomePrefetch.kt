package com.waypoint.app.ui.screens.home

import com.waypoint.app.data.model.CalendarEventDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Splash-time prefetch of today's events ONLY (no plan or live-traffic calls).
 * Started once per process and account. Home's first load takes the result once; any
 * later load (retry, pull-to-refresh, sync) goes through the normal path. Failures are kept
 * as results so Home shows its usual error. Same 20s limit as Home's own load.
 */
object HomePrefetch {
    internal const val TIMEOUT_MS = 20_000L
    internal const val MAX_AGE_MS = 60_000L

    private class Entry(val userId: String, val startedAt: Long, val result: CompletableDeferred<Result<List<CalendarEventDto>>>)

    private val lock = Any()
    private var entry: Entry? = null
    private var startedFor: String? = null

    internal var clock: () -> Long = { System.currentTimeMillis() }
    internal var scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** No-op when a Home fixture is active, when already started for this account, or userId is blank. */
    fun start(userId: String, fixtureActive: Boolean, fetch: suspend () -> List<CalendarEventDto>) {
        if (fixtureActive || userId.isBlank()) return
        val e: Entry
        synchronized(lock) {
            if (startedFor == userId) return
            startedFor = userId
            e = Entry(userId, clock(), CompletableDeferred())
            entry = e
        }
        scope.launch {
            val r: Result<List<CalendarEventDto>> = try {
                Result.success(withTimeout(TIMEOUT_MS) { fetch() })
            } catch (t: TimeoutCancellationException) {
                Result.failure(t)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Exception) {
                Result.failure(t)
            }
            e.result.complete(r)
        }
    }

    /** Returns the in-flight or finished result once, for the same account and if fresh. Null on any miss. */
    fun consume(userId: String?): CompletableDeferred<Result<List<CalendarEventDto>>>? = synchronized(lock) {
        val e = entry ?: return null
        entry = null
        if (userId == null || e.userId != userId || clock() - e.startedAt > MAX_AGE_MS) return null
        e.result
    }

    /** Sign-out: drop everything so the next account never sees old data. */
    fun clear() = synchronized(lock) { entry = null; startedFor = null }
}
