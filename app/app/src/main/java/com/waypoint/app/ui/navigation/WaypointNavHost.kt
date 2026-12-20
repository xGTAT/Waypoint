package com.waypoint.app.ui.navigation

import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Calendar as LuCalendar
import com.composables.icons.lucide.CalendarDays as LuCalendarDays
import com.composables.icons.lucide.MapPin as LuMapPin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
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
    pendingShareText: String? = null,
    onShareConsumed: () -> Unit = {},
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
        enterTransition = { com.waypoint.app.ui.design.wpEnter(reduced) },
        exitTransition = { com.waypoint.app.ui.design.wpExit(reduced) },
        popEnterTransition = { com.waypoint.app.ui.design.wpEnter(reduced) },
        popExitTransition = { com.waypoint.app.ui.design.wpExit(reduced) },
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

        composable(Screen.ShareEvent.route) {
            com.waypoint.app.ui.screens.share.ShareEventScreen(
                sharedText = pendingShareText.orEmpty(),
                onDone = {
                    onShareConsumed()
                    navController.navigate(Screen.Schedule.route) {
                        popUpTo(Screen.Home.route) { inclusive = false }
                        launchSingleTop = true
                    }
                },
            )
        }
    }

    // A text share lands here from MainActivity: open the confirm screen once.
    LaunchedEffect(pendingShareText, isLoggedIn) {
        if (isLoggedIn && !pendingShareText.isNullOrBlank()) {
            navController.navigate(Screen.ShareEvent.route) { launchSingleTop = true }
        }
    }
    if (tabs.any { it.first == route }) {
        WaypointBottomBar(route) { r ->
            // The tabs share one back stack, so the tab he came from stays underneath: back then
            // returns to that tab instead of always to Today (see tabAction).
            val stack = navController.currentBackStack.value.mapNotNull { it.destination.route }
            when (val action = tabAction(stack, r, Screen.Home.route)) {
                TabAction.None -> {}
                TabAction.BackToToday -> navController.popBackStack(Screen.Home.route, inclusive = false)
                is TabAction.BackTo -> navController.popBackStack(action.route, inclusive = false)
                is TabAction.Open -> navController.navigate(action.route) { launchSingleTop = true }
            }
        }
    }
    }
}

internal val bottomTabs = listOf(
    Triple(Screen.Home.route, "Today", Lucide.LuCalendar),
    Triple(Screen.Schedule.route, "Week", Lucide.LuCalendarDays),
    Triple(Screen.Places.route, "Places", Lucide.LuMapPin),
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
