package com.waypoint.app.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.waypoint.app.ui.screens.home.components.DepartureCountdown
import com.waypoint.app.ui.screens.home.components.EmptyState
import com.waypoint.app.ui.screens.home.components.EventCard
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Today") },
                actions = {
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = "Settings",
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.syncCalendar() },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(Icons.Rounded.Sync, contentDescription = "Sync Calendar")
            }
        },
    ) { innerPadding ->
        AnimatedContent(
            targetState = uiState,
            label = "homeContent",
        ) { state ->
            when (state) {
                is HomeUiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                is HomeUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                is HomeUiState.Success -> {
                    if (state.events.isEmpty()) {
                        EmptyState(modifier = Modifier.padding(innerPadding))
                    } else {
                        LazyColumn(
                            modifier = Modifier.padding(innerPadding),
                            contentPadding = PaddingValues(
                                horizontal = 16.dp,
                                vertical = 8.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Show departure countdown for the next upcoming event
                            val now = ZonedDateTime.now()
                            val nextEvent = state.events.firstOrNull { event ->
                                try {
                                    val eventLocal = OffsetDateTime.parse(event.startTime)
                                        .atZoneSameInstant(ZoneId.systemDefault())
                                    eventLocal.isAfter(now)
                                } catch (_: Exception) {
                                    false
                                }
                            }

                            if (nextEvent != null) {
                                item(key = "countdown") {
                                    val minutesLeft = try {
                                        val eventLocal = OffsetDateTime.parse(nextEvent.startTime)
                                            .atZoneSameInstant(ZoneId.systemDefault())
                                        ChronoUnit.MINUTES.between(
                                            ZonedDateTime.now(),
                                            eventLocal,
                                        ).toInt()
                                    } catch (_: Exception) {
                                        0
                                    }

                                    DepartureCountdown(
                                        eventTitle = nextEvent.title ?: "Next Event",
                                        minutesUntilDeparture = minutesLeft,
                                    )
                                }
                            }

                            // Event list
                            items(
                                items = state.events,
                                key = { it.id },
                            ) { event ->
                                EventCard(event = event)
                            }
                        }
                    }
                }
            }
        }
    }
}
