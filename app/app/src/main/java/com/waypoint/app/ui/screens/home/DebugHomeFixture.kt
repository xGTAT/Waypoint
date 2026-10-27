package com.waypoint.app.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * DEBUG BUILDS ONLY (BuildConfig.DEBUG is a compile-time false in release): holds Home in its loading state for a set time so the skeleton
 * and the loaded screen can be compared. "home_delay" (ms) in the wp_debug_fixture prefs. Never touches the account or the server.
 */
@Composable
internal fun debugHomeState(real: HomeUiState): HomeUiState {
    if (!com.waypoint.app.BuildConfig.DEBUG) return real
    val ctx = LocalContext.current
    val delayMs = remember { ctx.getSharedPreferences("wp_debug_fixture", android.content.Context.MODE_PRIVATE).getInt("home_delay", -1) }
    if (delayMs < 0) return real
    val done by produceState(false) {
        kotlinx.coroutines.delay(delayMs.toLong())
        value = true
    }
    return if (done) real else HomeUiState.Loading
}
