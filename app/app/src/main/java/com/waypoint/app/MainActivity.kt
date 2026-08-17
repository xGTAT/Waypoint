package com.waypoint.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.compose.rememberNavController
import com.waypoint.app.data.repository.AuthRepository
import com.waypoint.app.ui.navigation.WaypointNavHost
import com.waypoint.app.ui.theme.WaypointTheme
import dagger.hilt.android.AndroidEntryPoint
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.handleDeeplinks
import kotlinx.coroutines.flow.filterNotNull
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var supabaseClient: SupabaseClient

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        
        supabaseClient.handleDeeplinks(intent)
        
        enableEdgeToEdge()

        setContent {
            WaypointTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    // filterNotNull() ensures that once we know the auth state,
                    // we never regress back to null (e.g. when Supabase briefly
                    // re-initializes on app resume). This prevents the NavHost
                    // from being torn down and recreated, which would destroy
                    // ViewModels and cause unwanted auto-refreshes.
                    val isLoggedIn by remember {
                        authRepository.isLoggedIn.filterNotNull()
                    }.collectAsState(initial = null)

                    if (isLoggedIn == null) {
                        // First cold start only — waiting for session to load from disk
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        val navController = rememberNavController()
                        WaypointNavHost(
                            navController = navController,
                            isLoggedIn = isLoggedIn!!,
                        )
                    }
                }
            }
        }
    }
}
