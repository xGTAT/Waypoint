package com.waypoint.app.ui.navigation

/**
 * Sealed class representing all screens/routes in the app.
 * Using a sealed class makes navigation type-safe.
 */
sealed class Screen(val route: String) {
    data object Splash : Screen("splash")
    data object Login : Screen("login")
    data object Home : Screen("home")
    data object Settings : Screen("settings")
    data object Schedule : Screen("schedule")
    data object Places : Screen("places")
    data object ShareEvent : Screen("share_event")
}
