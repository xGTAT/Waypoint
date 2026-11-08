package com.waypoint.app.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.waypoint.app.data.model.CategoryDto

/**
 * DEBUG BUILDS ONLY (BuildConfig.DEBUG is a compile-time false in release): synthetic categories so loading and loaded rows can be compared.
 * Set via run-as in the wp_debug_fixture prefs: "cats" = "delayMs|name:bufferMin:isDefault;name:bufferMin:isDefault". Never touches the account or the server.
 */
@Composable
internal fun debugSettingsState(real: SettingsUiState): SettingsUiState {
    if (!com.waypoint.app.BuildConfig.DEBUG) return real
    val ctx = LocalContext.current
    val raw = remember { ctx.getSharedPreferences("wp_debug_fixture", android.content.Context.MODE_PRIVATE).getString("cats", null) } ?: return real
    val delay = raw.substringBefore("|").toLongOrNull() ?: 0L
    val cats = raw.substringAfter("|").split(";").filter { it.isNotBlank() }.mapIndexed { i, c ->
        val f = c.split(":")
        CategoryDto(i + 1, f[0], f.getOrNull(1)?.toIntOrNull() ?: 15, f.getOrNull(2) == "1")
    }
    val state = produceState(real.copy(categories = emptyList(), isLoading = true, errorMessage = null, loadFailed = false)) {
        kotlinx.coroutines.delay(delay)
        value = real.copy(categories = cats, isLoading = false, errorMessage = null, loadFailed = false)
    }
    return state.value
}

/** DEBUG BUILDS ONLY: remembered-count stand-in for fixture runs ("cats_hint" in wp_debug_fixture), so no real account hint is read or written. */
@Composable
internal fun debugCategoryHint(): Int? {
    if (!com.waypoint.app.BuildConfig.DEBUG) return null
    val ctx = LocalContext.current
    return remember { ctx.getSharedPreferences("wp_debug_fixture", android.content.Context.MODE_PRIVATE).getInt("cats_hint", -1) }
}
