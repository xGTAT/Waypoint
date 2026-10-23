package com.waypoint.app.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    isLoggedIn: Boolean,
    onNavigateToHome: () -> Unit,
    onNavigateToLogin: () -> Unit,
) {
    val text = "Waypoint"
    val letterAlphas = remember {
        text.map { Animatable(0f) }
    }

    val reduced = com.waypoint.app.ui.design.rememberReducedMotion()
    LaunchedEffect(Unit) {
        if (reduced) {
            letterAlphas.forEach { it.snapTo(1f) }
            delay(300)
            if (isLoggedIn) onNavigateToHome() else onNavigateToLogin()
            return@LaunchedEffect
        }
        // About 0.8 second for all letters to appear, each easing up into place
        val totalDuration = 800L
        val perLetterDelay = totalDuration / text.length

        text.indices.forEach { index ->
            launch {
                delay(perLetterDelay * index)
                letterAlphas[index].animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 280, easing = com.waypoint.app.ui.design.WpEase),
                )
            }
        }

        // Wait for animation + brief hold
        delay(totalDuration + 350)

        if (isLoggedIn) {
            onNavigateToHome()
        } else {
            onNavigateToLogin()
        }
    }

    SplashContent(letterAlphas.map { it.value })
}

@Composable
internal fun SplashContent(alphas: List<Float>) {
    val text = "Waypoint"
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Row {
            text.forEachIndexed { index, char ->
                Text(
                    text = char.toString(),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.alpha(alphas[index]).graphicsLayer { translationY = (1f - alphas[index]) * 10.dp.toPx() },
                )
            }
        }
    }
}
