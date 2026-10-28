package com.waypoint.app.alerts

import android.content.Context

/**
 * The "Start from my location" switch. When off, trips are planned from the saved home and the
 * phone's location is neither requested nor sent to the server, even if the permission is granted.
 */
object OriginModeStore {
    private fun prefs(c: Context) = c.getSharedPreferences("origin_mode", Context.MODE_PRIVATE)

    fun get(c: Context): Boolean = prefs(c).getBoolean("start_from_location", true)

    fun set(c: Context, on: Boolean): Boolean = prefs(c).edit().putBoolean("start_from_location", on).commit()
}

/** Pure decisions for the toggle, kept free of Android types so they are unit-testable. */
object OriginPolicy {
    enum class ToggleAction { TURN_ON, ASK_PERMISSION, TURN_OFF }

    /** Tap on the switch: turning on needs the location permission first; turning off never does. */
    fun onToggle(wantOn: Boolean, permissionGranted: Boolean): ToggleAction = when {
        !wantOn -> ToggleAction.TURN_OFF
        permissionGranted -> ToggleAction.TURN_ON
        else -> ToggleAction.ASK_PERMISSION
    }

    /** Backend plan origin: "auto" uses a fresh phone fix when there is one, "home" never does. */
    fun origin(startFromLocation: Boolean): String = if (startFromLocation) "auto" else "home"
}
