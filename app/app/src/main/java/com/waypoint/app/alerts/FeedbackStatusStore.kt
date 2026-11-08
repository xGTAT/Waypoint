package com.waypoint.app.alerts

import android.content.Context
import dagger.hilt.android.EntryPointAccessors

/** Durable status, separate from Android's optional notification permission. No event titles. */
object FeedbackStatusStore {
    fun prefs(c: Context) = c.getSharedPreferences("feedback_sync_status", Context.MODE_PRIVATE)
    fun account(c: Context): String? = EntryPointAccessors.fromApplication(c, RefreshEntryPoint::class.java).authRepository().currentUserId
    fun set(c: Context, event: String, message: String?) {
        val account = account(c) ?: return
        val editor = prefs(c).edit()
        if (message == null) editor.remove("$account:$event") else editor.putString("$account:$event", message)
        editor.commit()
    }
    fun messages(c: Context, account: String?): List<String> = if (account == null) emptyList() else
        prefs(c).all.filterKeys { it.startsWith("$account:") }.values.filterIsInstance<String>()
}
