package com.waypoint.app.ui.screens.places

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable

/**
 * Delays a destructive request so the user can undo it. Ids are hidden at once, the request
 * is sent after [delayMs], and undo cancels it. Once the request has started it can no
 * longer be undone. If the scope ends first (screen left, process killed) the request is
 * never sent, so nothing is removed that the user could not undo.
 */
class PendingDeletes(
    private val scope: CoroutineScope,
    private val delayMs: Long,
    private val commit: suspend (String) -> Unit,
    private val onDone: (String, Throwable?) -> Unit,
) {
    private val lock = Any()
    private val jobs = HashMap<String, Job>()
    private val committing = HashSet<String>()
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()
    private val _started = MutableStateFlow<Set<String>>(emptySet())
    /** Ids whose request has started. Undo is no longer possible for these. */
    val started: StateFlow<Set<String>> = _started.asStateFlow()

    fun schedule(id: String) {
        synchronized(lock) {
            if (jobs.containsKey(id)) return
            _ids.update { it + id }
            jobs[id] = scope.launch {
                var failure: Throwable? = null
                try {
                    delay(delayMs)
                    synchronized(lock) { committing.add(id) }; _started.update { it + id }
                    withContext(NonCancellable) { commit(id) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failure = e
                }
                synchronized(lock) { jobs.remove(id); committing.remove(id) }; _started.update { it - id }
                _ids.update { it - id }
                onDone(id, failure)
            }
        }
    }

    /** Cancels every delete that has not started (used on sign-out). Started ones cannot be recalled. */
    fun cancelAll() {
        val cancelled = synchronized(lock) {
            jobs.keys.filter { !committing.contains(it) }.mapNotNull { k -> jobs.remove(k)?.let { k to it } }
        }
        cancelled.forEach { (k, j) -> j.cancel(); _ids.update { it - k } }
    }

    /** Returns true when the delete was cancelled, false if it already started or was never pending. */
    fun undo(id: String): Boolean {
        val job = synchronized(lock) {
            if (committing.contains(id)) return false
            jobs.remove(id) ?: return false
        }
        job.cancel()
        _ids.update { it - id }
        return true
    }
}
/** Process-owned queue so the undo window keeps its deadline when the screen is left. */
internal object PlaceDeleteQueue {
    private val processScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile var repo: com.waypoint.app.data.repository.PlanRepository? = null
    @Volatile var done: ((String, Throwable?) -> Unit)? = null
    @Volatile var failure: String? = null
    fun takeFailure(): String? { val f = failure; failure = null; return f }
    /** Sign-out boundary: drop unstarted deletes and the session-bound repository. */
    fun onSignOut() { shared.cancelAll(); repo = null; done = null; failure = null }
    val shared = PendingDeletes(processScope, 6000, { id -> checkNotNull(repo).deletePlace(id) }, { id, e -> done?.invoke(id, e) })
}