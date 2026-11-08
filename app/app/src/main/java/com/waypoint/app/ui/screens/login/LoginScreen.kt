package com.waypoint.app.ui.screens.login

import com.composables.icons.lucide.Lucide

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val isLoggedIn by viewModel.isLoggedIn.collectAsState(initial = false)
    val snackbarHostState = remember { SnackbarHostState() }

    // Navigate on successful sign-in (deep link returned successfully)
    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn == true) {
            viewModel.onLoginSuccess() // Sync token to backend
            onLoginSuccess() // Navigate to Home
        }
    }

    val signOutNotice by viewModel.signOutNotice.collectAsState()
    LaunchedEffect(signOutNotice) { signOutNotice?.let { snackbarHostState.showSnackbar(it) } }

    // Show errors in snackbar
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        // The splash's settled mark glides up from screen centre into the logo spot, shared-element-style.
        val reducedMotion = com.waypoint.app.ui.design.rememberReducedMotion()
        val glide = remember { androidx.compose.animation.core.Animatable(if (reducedMotion) 1f else 0f) }
        var markCenter by remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
        var boxCenter by remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
        LaunchedEffect(markCenter, boxCenter) {
            if (!reducedMotion && markCenter != null && boxCenter != null && glide.value == 0f) {
                kotlinx.coroutines.delay(320)  // let the nav fade settle before the glide
                glide.animateTo(1f, androidx.compose.animation.core.tween(450, easing = com.waypoint.app.ui.design.WpEase))
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .onGloballyPositioned { c -> if (boxCenter == null) boxCenter = c.positionInRoot() + androidx.compose.ui.geometry.Offset(c.size.width / 2f, c.size.height / 2f) },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 32.dp),
                ) {
                    // 0.64533 = splash mark width (MARK_W_UNITS * UNIT_DP) over 80dp, so the handoff is pixel-exact
                    com.waypoint.app.ui.design.WaypointMark(
                        Modifier
                            .size(80.dp)
                            .onGloballyPositioned { c -> if (markCenter == null) markCenter = c.positionInRoot() + androidx.compose.ui.geometry.Offset(c.size.width / 2f, c.size.height / 2f) }
                            .graphicsLayer {
                                val mc = markCenter; val bc = boxCenter
                                if (mc != null && bc != null) {
                                    val p = 1f - glide.value
                                    translationX = (bc.x - mc.x) * p
                                    translationY = (bc.y - mc.y) * p
                                    val s = 0.64533f + (1f - 0.64533f) * glide.value
                                    scaleX = s; scaleY = s
                                } else if (!reducedMotion) alpha = 0f
                            },
                    )
                    // Everything below fades in as the mark lands.
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer { alpha = glide.value }) {

                    Spacer(modifier = Modifier.height(24.dp))

                    // Title
                    Text(
                        text = "Waypoint",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Subtitle
                    Text(
                        text = "Know exactly when to leave.\nNever be late again.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(48.dp))

                    // Google Sign-In Button
                    val activity = androidx.compose.ui.platform.LocalContext.current as android.app.Activity
                    val authzLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult(),
                    ) { result -> viewModel.onAuthorizationResult(result.data) }
                    Button(
                        onClick = {
                            viewModel.launchGoogleSignIn(activity) { pendingIntent ->
                                authzLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(pendingIntent).build())
                            }
                        },
                        modifier = Modifier
                            .widthIn(max = 270.dp)
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, androidx.compose.ui.graphics.Color(0xFF8E918F), androidx.compose.foundation.shape.RoundedCornerShape(14.dp)),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = androidx.compose.ui.graphics.Color(0xFF131314),
                            contentColor = androidx.compose.ui.graphics.Color(0xFFE3E3E3),
                        ),
                        enabled = !uiState.isLoading,
                    ) {
                        if (uiState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(com.waypoint.app.R.drawable.google_g),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Continue with Google",
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    val showServer = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
                }
            }
        }
    }
}
