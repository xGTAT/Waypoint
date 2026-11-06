package com.waypoint.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.compose.rememberNavController
import com.waypoint.app.data.repository.AuthRepository
import com.waypoint.app.data.repository.CalendarRepository
import com.waypoint.app.ui.screens.home.DebugRouteFixture
import com.waypoint.app.ui.screens.home.HomePrefetch
import com.waypoint.app.ui.navigation.WaypointNavHost
import com.waypoint.app.ui.theme.WaypointTheme
import dagger.hilt.android.AndroidEntryPoint
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.handleDeeplinks
import kotlinx.coroutines.flow.filterNotNull
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /** Text shared into the app (Share -> Waypoint), waiting for the confirm screen. */
    private val pendingShareText = androidx.compose.runtime.mutableStateOf<String?>(null)

    private fun extractShare(intent: android.content.Intent?) {
        if (intent?.action == android.content.Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            intent.getStringExtra(android.content.Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let {
                pendingShareText.value = it
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        // Deep links (e.g. the Supabase OAuth callback) also arrive here when this
        // singleTop activity is already on top - handleDeeplinks ignores non-auth intents.
        supabaseClient.handleDeeplinks(intent)
        extractShare(intent)
    }

    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var supabaseClient: SupabaseClient

    @Inject
    lateinit var calendarRepository: CalendarRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        supabaseClient.handleDeeplinks(intent)
        extractShare(intent)

        enableEdgeToEdge()

        // Keep the system splash on screen until the session is resolved.
        // This eliminates the blank gap between the OS splash and our
        // Compose splash animation.
        var sessionResolved = false
        splashScreen.setKeepOnScreenCondition { !sessionResolved }

        setContent {
            WaypointTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val isLoggedIn by remember {
                        authRepository.isLoggedIn.filterNotNull()
                    }.collectAsState(initial = null)

                    // Once we know the auth state, dismiss the system splash
                    LaunchedEffect(isLoggedIn) {
                        if (isLoggedIn != null) {
                            sessionResolved = true
                        }
                    }

                    if (isLoggedIn != null) {
                        // Events-only prefetch: start before Home exists so its first load can reuse it.
                        remember(isLoggedIn) {
                            if (isLoggedIn == true) {
                                authRepository.currentUserId?.let { uid ->
                                    HomePrefetch.start(uid, DebugRouteFixture.active(applicationContext)) { calendarRepository.getTodaysEvents() }
                                }
                            }
                        }
                        val navController = rememberNavController()
                        WaypointNavHost(
                            navController = navController,
                            isLoggedIn = isLoggedIn!!,
                            pendingShareText = pendingShareText.value,
                            onShareConsumed = { pendingShareText.value = null },
                        )
                        if (isLoggedIn == true) {
                            com.waypoint.app.alerts.BatteryPromptEffect()
                            com.waypoint.app.alerts.MissedAlertEffect()
                        }
                    }
                }
            }
        }
    }
}
