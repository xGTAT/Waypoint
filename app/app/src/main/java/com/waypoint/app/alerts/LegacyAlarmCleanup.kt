package com.waypoint.app.alerts

/** Durable markers for the legacy-alarm cleanup. Writes must be synchronous. */
interface CleanupState {
    fun epochDone(): Int
    fun pending(): Boolean
    fun setPending(v: Boolean): Boolean
    fun setEpochDone(e: Int): Boolean
}

/**
 * One cleanup per EPOCH (bump EPOCH to force it again, works for debug builds with an
 * unchanged versionCode). AlarmManager cannot list alarms, so orphans with no registry
 * entry are only removable by cancelAll(), which is always followed by a re-arm from the
 * durable store. The pending marker is written BEFORE cancelling and cleared only after
 * the re-arm finished, so a crash, exception or cancelled coroutine in between leaves
 * pending=true and the next run repeats cancel plus re-arm. The store is never modified.
 * No clock is used, so clock rollback cannot affect it. API under 34 cannot clean.
 */
object LegacyAlarmCleanup {
    const val EPOCH = 2

    /** true when nothing is left to do, false when it must be retried or is unsupported. */
    fun run(state: CleanupState, apiLevel: Int, cancelAllOwn: () -> Unit, rearm: () -> Unit): Boolean {
        if (apiLevel < 34) return false
        if (state.epochDone() == EPOCH && !state.pending()) return true
        return try {
            if (!state.setPending(true)) return false  // marker not durable: do not cancel
            cancelAllOwn()
            rearm()
            if (!state.setEpochDone(EPOCH)) return false  // keep pending, retry next run
            state.setPending(false)  // if this fails the retry is harmless
            true
        } catch (e: Exception) {
            false
        }
    }
}
