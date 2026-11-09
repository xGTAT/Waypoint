package com.waypoint.app.alerts

import android.content.Context
import com.waypoint.app.ui.screens.home.LastLocation

/**
 * Device-local cache of the freshest phone fix the app read under "Start from my location", so the
 * Last seen map state still has a point when location is off or no fix is available at load. The
 * fix (with its real time) stays in app-private storage, is never uploaded, and is cleared on
 * sign-out. Nothing is read or written here while the toggle is off.
 */
object LastSeenStore {
    private fun prefs(c: Context) = c.getSharedPreferences("last_seen", Context.MODE_PRIVATE)

    fun read(c: Context): LastLocation? =
        com.waypoint.app.ui.screens.home.LastSeenCache.decode(prefs(c).getString("fix", null))

    fun write(c: Context, fix: LastLocation) {
        prefs(c).edit().putString("fix", com.waypoint.app.ui.screens.home.LastSeenCache.encode(fix)).apply()
    }

    fun clear(c: Context) { prefs(c).edit().remove("fix").apply() }
}
