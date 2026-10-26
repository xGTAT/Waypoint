package com.waypoint.app.ui.screens.settings

/** Lets one submit run at a time: a second tap while the first is running is refused. */
internal class SubmitGuard {
    private val busy = java.util.concurrent.atomic.AtomicBoolean(false)
    fun tryStart(): Boolean = busy.compareAndSet(false, true)
    fun finish() { busy.set(false) }
}

/** The add dialog closes only when a submit finished and succeeded; on failure it stays open with its input. */
internal fun closeAfterCreate(submitted: Boolean, creating: Boolean, succeeded: Boolean): Boolean =
    submitted && !creating && succeeded

/** Optimistic list for a buffer change; the caller keeps the old list to put back on failure. */
fun withBuffer(list: List<com.waypoint.app.data.model.CategoryDto>, id: Int, buffer: Int): List<com.waypoint.app.data.model.CategoryDto> =
    list.map { if (it.id == id) it.copy(bufferMinutes = buffer) else it }

/** Undo one failed buffer save. Touches only [id], and only when [version] is still the latest save for it. */
fun rollbackBuffer(list: List<com.waypoint.app.data.model.CategoryDto>, id: Int, previous: Int?, version: Int, latest: Int): List<com.waypoint.app.data.model.CategoryDto> =
    if (previous == null || version != latest) list else withBuffer(list, id, previous)
