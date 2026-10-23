package com.waypoint.app.ui.navigation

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

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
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
            )
        }

        composable(Screen.Schedule.route) {
            ScheduleScreen(
                onBack = { navController.popBackStack() },
                onOpenPlaces = { navController.navigate(Screen.Places.route) },
            )
        }

        composable(Screen.Places.route) {
            PlacesScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
