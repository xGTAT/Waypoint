package com.waypoint.app.ui.screens.settings

import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ArrowLeft as LuArrowLeft
import com.composables.icons.lucide.LogOut as LuLogOut
import com.composables.icons.lucide.Plus as LuPlus
import com.composables.icons.lucide.Trash2 as LuTrash2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.waypoint.app.data.model.CategoryDto

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val realState by viewModel.uiState.collectAsState()
    val uiState = debugSettingsState(realState)
    // Remember how many categories the user had, so the next load can reserve the same room. Synthetic debug state is never stored.
    val context = androidx.compose.ui.platform.LocalContext.current
    val hintPrefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("wp_ui_hints", android.content.Context.MODE_PRIVATE)
    // The hint belongs to one account: no signed-in account means no hint, and another account never sees this one.
    val hintKey = remember { viewModel.accountId()?.let { "categories_count_$it" } }
    val debugHint = if (uiState !== realState) debugCategoryHint() else null
    val lastCategoryCount = remember { debugHint ?: hintKey?.let { hintPrefs.getInt(it, -1) } ?: -1 }
    androidx.compose.runtime.LaunchedEffect(realState.isLoading, realState.categories.size, realState.errorMessage, realState.loadFailed) {
        if (hintKey != null && uiState === realState && !realState.isLoading && realState.errorMessage == null && !realState.loadFailed) hintPrefs.edit().putInt(hintKey, realState.categories.size).apply()
    }
    val feedbackAccount = remember { viewModel.accountId() }
    var feedbackMessages by remember { mutableStateOf(com.waypoint.app.alerts.FeedbackStatusStore.messages(context, feedbackAccount)) }
    androidx.compose.runtime.DisposableEffect(context, feedbackAccount) {
        val prefs = com.waypoint.app.alerts.FeedbackStatusStore.prefs(context)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            feedbackMessages = com.waypoint.app.alerts.FeedbackStatusStore.messages(context, feedbackAccount)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showAddDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var submitted by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(uiState.isCreating) {
        if (submitted && !uiState.isCreating) {
            if (closeAfterCreate(submitted, uiState.isCreating, uiState.createSucceeded)) showAddDialog = false
            submitted = false
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            MediumTopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Lucide.LuArrowLeft, "Back")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Ã¢â€â‚¬Ã¢â€â‚¬ Section: Event Categories Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
            item {
                com.waypoint.app.ui.design.ModePicker(
                    value = uiState.preferredMode, label = "Preferred mode",
                    metroAvailable = com.waypoint.app.ui.design.MetroAvailability.home(androidx.compose.ui.platform.LocalContext.current, uiState.homeLat, uiState.homeLng), enabled = !uiState.modeSaving && !uiState.isLoading,
                    onChange = { viewModel.setPreferredMode(it ?: "car", context) },
                )
                Text("Get-ready alert 10 minutes before leave time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
            item {
                Column(Modifier.fillMaxWidth()) {
                    Text("Trip feedback", style = MaterialTheme.typography.titleMedium)
                    Text(if (feedbackMessages.isEmpty()) "No feedback waiting to sync." else if (feedbackMessages.any { it.contains("could not") }) "Some feedback could not be saved. Check your connection and account." else "Feedback is saved on this device and waiting to sync. Waypoint will retry when connected.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Event Categories",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Lucide.LuPlus, "Add Category")
                    }
                }
            }

            if (!showAddDialog) { uiState.errorMessage?.let { msg -> item { Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) } } }
            if (!showAddDialog && uiState.loadFailed) { item { TextButton(onClick = { viewModel.loadCategories() }) { Text("Retry") } } }
            if (uiState.isLoading && uiState.errorMessage == null && uiState.categories.isEmpty()) { item { com.waypoint.app.ui.screens.home.components.CategoriesSkeleton(lastCategoryCount) } }

if (!uiState.isLoading && uiState.errorMessage == null && uiState.categories.isEmpty()) { item { Text("No categories yet. Tap + to add one.", style = MaterialTheme.typography.bodyMedium) } }

                items(
                items = uiState.categories,
                key = { it.id },
            ) { category ->
                CategoryItem(
                    category = category,
                    onBufferChanged = { newBuffer ->
                        viewModel.updateBuffer(category.id, newBuffer)
                    },
                    onDelete = { viewModel.deleteCategory(category.id) },
                )
            }

            // Ã¢â€â‚¬Ã¢â€â‚¬ Section: Account Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
            item {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Account",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            item {
                val signedInEmail = remember { viewModel.accountEmail() }
                if (signedInEmail != null) Column(Modifier.fillMaxWidth()) {
                    Text("Signed in as", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(signedInEmail, style = MaterialTheme.typography.bodyLarge)
                }
            }

            item {
                FilledTonalButton(
                    onClick = { viewModel.signOut() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Lucide.LuLogOut, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out")
                }
                
            }

            if (SavedDataDeleteCapability.AVAILABLE) {
                item {
                    var confirmOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    androidx.compose.material3.TextButton(onClick = { confirmOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Delete saved data") }
                    if (confirmOpen) DeleteSavedDataDialog(onConfirm = { t -> confirmOpen = false; viewModel.deleteSavedData(t) }, onDismiss = { confirmOpen = false })
                    uiState.deleteMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }

        item {
            var showPrivacy by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                androidx.compose.material3.TextButton(onClick = { showPrivacy = !showPrivacy }, modifier = Modifier.fillMaxWidth()) {
                    Text("Privacy and data", modifier = Modifier.weight(1f))
                    Text(if (showPrivacy) "Hide" else "Show")
                }
                if (showPrivacy) {
                    Text(
                        "Your calendar events are read from Google Calendar and stored in your Waypoint account.\n\n" +
                            "You sign in with Google. Google handles the sign-in, and Supabase hosts your Waypoint account and sign-in session.\n\n" +
                            "Map tiles load from OpenFreeMap (tiles.openfreemap.org), which can see your IP address and the map area you view. Map data is from OpenStreetMap contributors.\n\n" +
                            "To estimate travel time, Waypoint sends your Home and event locations to its server, which asks TomTom for traffic-aware routes. If you allow location access and a recent fix exists, your approximate location is used as the start instead of Home.\n\n" +
                            "Google Maps opens only when you tap Open in Google Maps, and Google may adjust the route.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        }
    }

    // Ã¢â€â‚¬Ã¢â€â‚¬ Add Category Dialog Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
    if (showAddDialog) {
        AddCategoryDialog(
            creating = uiState.isCreating,
            error = uiState.createError,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, buffer ->
                viewModel.createCategory(name, buffer)
                submitted = true
            },
        )
    }
}

@Composable
private fun CategoryItem(
    category: CategoryDto,
    onBufferChanged: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    var sliderValue by remember(category.bufferMinutes) {
        mutableFloatStateOf(category.bufferMinutes.toFloat())
    }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), // same 48dp header row for default and deletable cards, matching the loading skeleton
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = category.name,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "${sliderValue.toInt()} min buffer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (!category.isDefault) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Lucide.LuTrash2,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                onValueChangeFinished = { onBufferChanged(sliderValue.toInt()) },
                valueRange = 0f..60f,
                steps = 11,
            )
        }
    }
}

@Composable
private fun AddCategoryDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, bufferMinutes: Int) -> Unit,
    creating: Boolean = false,
    error: String? = null,
) {
    var name by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var buffer by androidx.compose.runtime.saveable.rememberSaveable { mutableFloatStateOf(10f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Category") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Buffer: ${buffer.toInt()} minutes",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = buffer,
                    onValueChange = { buffer = it },
                    valueRange = 0f..60f,
                    steps = 11,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, buffer.toInt()) },
                enabled = name.isNotBlank() && !creating,
            ) {
                Text(if (creating) "Adding..." else "Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@androidx.compose.runtime.Composable
internal fun CategoriesLoading() = com.waypoint.app.ui.screens.home.components.CategoriesSkeleton()
