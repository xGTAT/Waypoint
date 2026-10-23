package com.waypoint.app.ui.screens.places

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.waypoint.app.alerts.AlertScheduler
import com.waypoint.app.alerts.Notifier
import com.waypoint.app.data.model.GeocodeResultDto

internal enum class Target { HOME, PLACE }

@Composable
fun PlacesScreen(onBack: () -> Unit, vm: PlacesViewModel = hiltViewModel()) {
    val st by vm.state.collectAsState()
    val ctx = LocalContext.current
    var target by remember { mutableStateOf<Target?>(null) }
    var notifOk by remember { mutableStateOf(Notifier.canNotify(ctx)) }
    var exactOk by remember { mutableStateOf(AlertScheduler.exactAllowed(ctx)) }
    LifecycleResumeEffect(Unit) {
        notifOk = Notifier.canNotify(ctx); exactOk = AlertScheduler.exactAllowed(ctx); onPauseOrDispose { }
    }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifOk = it }
    val askLoc = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    PlacesBody(
        st = st, notifOk = notifOk, exactOk = exactOk, onBack = onBack,
        onAskNotif = { if (Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) },
        onAskExact = {
            if (Build.VERSION.SDK_INT >= 31) ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
        },
        onAskLocation = { askLoc.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
        onBufferChosen = vm::setDefaultBuffer, onDelete = vm::deletePlace,
        onChangeHome = { target = Target.HOME; vm.clearResults() },
        onAddPlace = { target = Target.PLACE; vm.clearResults() },
        serverCard = { ServerCard() },
    )

    target?.let { t ->
        SearchDialog(t, st.results, st.searching, onSearch = vm::search, onDismiss = { target = null; vm.clearResults() }) { r, name ->
            if (t == Target.HOME) vm.setHome(r, name.ifBlank { "Home" }) else vm.addPlace(r, name.ifBlank { r.displayName.substringBefore(",") })
            target = null
        }
    }
}

@Composable
private fun ServerCard() {
    var showServer by remember { mutableStateOf(false) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Server", fontWeight = FontWeight.Bold)
            Text("Waypoint backend on your computer.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { showServer = true }) { Text("Change server address") }
        }
    }
    if (showServer) com.waypoint.app.ui.screens.common.ServerAddressDialog(onDismiss = { showServer = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacesBody(
    st: PlacesState, notifOk: Boolean, exactOk: Boolean, onBack: () -> Unit,
    onAskNotif: () -> Unit, onAskExact: () -> Unit, onAskLocation: () -> Unit,
    onBufferChosen: (Int) -> Unit, onDelete: (String) -> Unit, onChangeHome: () -> Unit, onAddPlace: () -> Unit,
    serverCard: @Composable () -> Unit,
) {
    var buf by remember(st.profile.defaultBufferMinutes) { mutableFloatStateOf(st.profile.defaultBufferMinutes.toFloat()) }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Places and alerts") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            st.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Home", fontWeight = FontWeight.Bold)
                        Text(st.profile.homeAddress ?: st.profile.homeName ?: "Not set. Needed to estimate your trips.")
                        TextButton(onClick = onChangeHome) { Text(if (st.profile.homeLat == null) "Set home" else "Change home") }
                    }
                }
            }
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Arrive early by ${buf.toInt()} min", fontWeight = FontWeight.Bold)
                        Text("Your general preference. It applies to events without a category or their own setting.", style = MaterialTheme.typography.bodySmall)
                        Slider(value = buf, onValueChange = { buf = it }, valueRange = 0f..60f, steps = 11,
                            onValueChangeFinished = { onBufferChosen(buf.toInt()) })
                    }
                }
            }
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Leave alerts", fontWeight = FontWeight.Bold)
                        if (!notifOk) {
                            Text("Notifications are off, so you will not be told when to leave.", color = MaterialTheme.colorScheme.error)
                            Button(onClick = onAskNotif) { Text("Allow notifications") }
                        } else Text("Notifications are on.")
                        if (!exactOk) {
                            Text("Exact alarms are off. Alerts can arrive a few minutes late.", color = MaterialTheme.colorScheme.error)
                            Button(onClick = onAskExact) { Text("Allow exact alarms") }
                        } else Text("Alerts fire at the exact time.")
                        Text("Optional: share approximate location so trips start from where you are, not home.", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onAskLocation) { Text("Allow location") }
                    }
                }
            }
            item { serverCard() }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Saved places", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onAddPlace) { Text("Add place") }
                }
            }
            if (st.places.isEmpty()) item { Text("Add places like College or Gym, then assign them to events.") }
            items(st.places, key = { it.id }) { p ->
                ListItem(
                    headlineContent = { Text(p.name) },
                    supportingContent = { Text(p.address ?: "${p.lat}, ${p.lng}", maxLines = 2) },
                    trailingContent = { IconButton(onClick = { onDelete(p.id) }) { Icon(Icons.Outlined.Delete, "Delete") } },
                )
            }
        }
    }
}

@Composable
internal fun SearchDialog(
    t: Target, results: List<GeocodeResultDto>, searching: Boolean,
    onSearch: (String) -> Unit, onDismiss: () -> Unit, onPick: (GeocodeResultDto, String) -> Unit,
) {
    var q by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(if (t == Target.HOME) "Home" else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (t == Target.HOME) "Set home" else "Add a place") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t == Target.PLACE) OutlinedTextField(name, { name = it }, label = { Text("Name (e.g. College)") }, singleLine = true)
                OutlinedTextField(q, { q = it }, label = { Text("Search address") }, singleLine = true,
                    trailingIcon = { TextButton(onClick = { onSearch(q) }) { Text("Search") } })
                if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(results) { r ->
                        Text(r.displayName, Modifier.fillMaxWidth().clickable { onPick(r, name) }.padding(vertical = 10.dp),
                            style = MaterialTheme.typography.bodyMedium)
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
