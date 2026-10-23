package com.waypoint.app.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.waypoint.app.ui.screens.home.HomeScreen
import com.waypoint.app.ui.screens.login.LoginScreen
import com.waypoint.app.ui.screens.settings.SettingsScreen
import com.waypoint.app.ui.screens.schedule.ScheduleScreen
import com.waypoint.app.ui.screens.places.PlacesScreen

import com.waypoint.app.ui.screens.splash.SplashScreen
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import com.waypoint.app.ui.design.WpEase
import com.waypoint.app.ui.design.WpFastMs
import com.waypoint.app.ui.design.WpMediumMs

@Composable
fun WaypointNavHost(
    navController: NavHostController,
    isLoggedIn: Boolean,
    modifier: Modifier = Modifier,
) {
    // Start at Splash screen, let it handle the initial routing after animation
    val startDestination = Screen.Splash.route

    // React to auth state changes (e.g. sign-out → redirect to login).
    // Skip if we're still on the splash screen — it handles its own routing.
    LaunchedEffect(isLoggedIn) {
        val currentRoute = navController.currentDestination?.route
        if (!isLoggedIn && currentRoute != Screen.Splash.route) {
            navController.navigate(Screen.Login.route) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val tabs = bottomTabs
    val reduced = com.waypoint.app.ui.design.rememberReducedMotion()
    Column(modifier) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars),
        enterTransition = { if (reduced) EnterTransition.None else fadeIn(tween(WpMediumMs, 40, WpEase)) + scaleIn(tween(WpMediumMs, 40, WpEase), 0.985f) },
        exitTransition = { if (reduced) ExitTransition.None else fadeOut(tween(WpFastMs)) },
        popEnterTransition = { if (reduced) EnterTransition.None else fadeIn(tween(WpMediumMs, 40, WpEase)) + scaleIn(tween(WpMediumMs, 40, WpEase), 0.985f) },
        popExitTransition = { if (reduced) ExitTransition.None else fadeOut(tween(WpFastMs)) },
    ) {
        composable(Screen.Splash.route) {
            SplashScreen(
                isLoggedIn = isLoggedIn,
                onNavigateToHome = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                },
                onNavigateToLogin = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
            )
        }

        composable(Screen.Home.route) {
            HomeScreen(
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onNavigateToSchedule = { navController.navigate(Screen.Schedule.route) },
                onOpenPlaces = { navController.navigate(Screen.Places.route) },
            )
        }

        composable(Screen.Schedule.route) {
            ScheduleScreen(
                onOpenPlaces = { navController.navigate(Screen.Places.route) },
            )
        }

        composable(Screen.Places.route) {
            PlacesScreen(onOpenSettings = { navController.navigate(Screen.Settings.route) })
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
    if (tabs.any { it.first == route }) {
        WaypointBottomBar(route) { r ->
            if (route != r) navController.navigate(r) {
                popUpTo(Screen.Home.route) { inclusive = false }
                launchSingleTop = true
            }
        }
    }
    }
}

internal val bottomTabs = listOf(
    Triple(Screen.Home.route, "Today", Icons.Outlined.Today),
    Triple(Screen.Schedule.route, "Week", Icons.Outlined.CalendarMonth),
    Triple(Screen.Places.route, "Places", Icons.Outlined.Place),
)

@Composable
internal fun WaypointBottomBar(route: String?, onSelect: (String) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        bottomTabs.forEach { (r, label, icon) ->
            NavigationBarItem(
                selected = route == r,
                onClick = { onSelect(r) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
