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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.*
import com.waypoint.app.ui.design.*
import androidx.compose.foundation.background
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
fun PlacesScreen(onOpenSettings: () -> Unit = {}, vm: PlacesViewModel = hiltViewModel()) {
    val st by vm.state.collectAsState()
    val ctx = LocalContext.current
    var target by remember { mutableStateOf<Target?>(null) }
    var notifOk by remember { mutableStateOf(Notifier.canNotify(ctx)) }
    var exactOk by remember { mutableStateOf(AlertScheduler.exactAllowed(ctx)) }
    LifecycleResumeEffect(Unit) {
        notifOk = Notifier.canNotify(ctx); exactOk = AlertScheduler.exactAllowed(ctx); onPauseOrDispose { }
    }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifOk = it }
    var locOk by remember { mutableStateOf(androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    val askLoc = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { locOk = it }

    PlacesBody(
        st = st, notifOk = notifOk, exactOk = exactOk, locationOk = locOk, onOpenSettings = onOpenSettings,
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
        SearchDialog(t, st.results, st.searching, st.searchAttempted, st.error, onSearch = vm::search, onDismiss = { target = null; vm.clearResults() }) { r, name ->
            if (t == Target.HOME) vm.setHome(r, name.ifBlank { "Home" }) else vm.addPlace(r, name.ifBlank { r.displayName.substringBefore(",") })
            target = null
        }
    }
}

@Composable
private fun ServerCard() {
    var showServer by remember { mutableStateOf(false) }
    SetupCard(Modifier.padding(0.dp)) {
        SetupRow(Icons.Outlined.Dns, "Server", "Waypoint backend on your computer", divider = false, onClick = { showServer = true }) { Chevron() }
    }
    if (showServer) com.waypoint.app.ui.screens.common.ServerAddressDialog(onDismiss = { showServer = false })
}

/** Places and alerts, as drawn in the approved Setup mockup. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun PlacesBody(
    st: PlacesState, notifOk: Boolean, exactOk: Boolean, locationOk: Boolean = false,
    onAskNotif: () -> Unit, onAskExact: () -> Unit, onAskLocation: () -> Unit,
    onBufferChosen: (Int) -> Unit, onDelete: (String) -> Unit, onChangeHome: () -> Unit, onAddPlace: () -> Unit,
    onOpenSettings: () -> Unit = {},
    serverCard: @Composable () -> Unit,
) {
    var buf by remember(st.profile.defaultBufferMinutes) { mutableFloatStateOf(st.profile.defaultBufferMinutes.toFloat()) }
    var deleting by remember { mutableStateOf<com.waypoint.app.data.model.PlaceDto?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Setup", "Places and alerts")
        st.error?.let { Text(it, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error) }
        SetupCard {
            SetupRow(Icons.Outlined.Home, st.profile.homeName ?: "Home", st.profile.homeAddress ?: "Not set. Needed to estimate your trips.",
                onClick = onChangeHome) { Chevron() }
            st.places.forEach { p ->
                SetupRow(Icons.Outlined.Place, p.name, p.address ?: "${p.lat}, ${p.lng}", onClick = { deleting = p }) {
                    Icon(Icons.Outlined.Delete, "Delete ${p.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth().clickable(onClick = onAddPlace).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Outlined.Add)
                Spacer(Modifier.width(14.dp))
                Text("Add a place", style = WpType.rowTitle, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(14.dp))
        SetupCard {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Arrive early", style = WpType.rowTitle, modifier = Modifier.weight(1f))
                    Text("${buf.toInt()} min", style = WpType.section, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = buf, onValueChange = { buf = it }, valueRange = 0f..60f,
                    onValueChangeFinished = { buf = (Math.round(buf / 5f) * 5).toFloat(); onBufferChosen(buf.toInt()) },
                    thumb = { Box(Modifier.size(26.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape)) },
                    track = { st ->
                        SliderDefaults.Track(st, Modifier.height(6.dp), thumbTrackGapSize = 0.dp, trackInsideCornerSize = 0.dp, drawStopIndicator = null,
                            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant))
                    },
                )
                Text("Used unless an event has its own", style = WpType.rowSub, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(14.dp))
        SetupCard {
            SetupRow(Icons.Outlined.Notifications, "Notifications", if (notifOk) "On" else "Off, so you will not be told when to leave",
                onClick = if (notifOk) null else onAskNotif) {
                if (notifOk) Icon(Icons.Outlined.Check, "On", tint = MaterialTheme.colorScheme.tertiary.copy(alpha = 1f))
                else Icon(Icons.Outlined.WarningAmber, "Off", tint = MaterialTheme.colorScheme.primary)
            }
            SetupRow(Icons.Outlined.Schedule, "Exact timing", if (exactOk) "Alerts fire at the exact time" else "Off, alerts can arrive a few minutes late",
                onClick = if (exactOk) null else onAskExact) {
                if (exactOk) Icon(Icons.Outlined.Check, "On", tint = MaterialTheme.colorScheme.tertiary.copy(alpha = 1f))
                else Icon(Icons.Outlined.WarningAmber, "Off", tint = MaterialTheme.colorScheme.primary)
            }
            SetupRow(Icons.Outlined.MyLocation, "Start from my location", "Otherwise trips start from home", divider = false) {
                WpSwitch(locationOk) { if (it) onAskLocation() }
            }
        }
        Spacer(Modifier.height(14.dp))
        SetupCard {
            SetupRow(Icons.Outlined.Category, "Event categories and account", "Category buffers, sign out", divider = false, onClick = onOpenSettings) { Chevron() }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.padding(horizontal = 16.dp)) { serverCard() }
        Spacer(Modifier.height(24.dp))
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${p.name}?") },
            text = { Text("Events using this place keep no location until you assign another.") },
            confirmButton = { TextButton(onClick = { onDelete(p.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun SearchDialog(
    t: Target, results: List<GeocodeResultDto>, searching: Boolean, attempted: Boolean, error: String?,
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
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                if (!searching && error == null && attempted && results.isEmpty())
                    Text("No matches. Try a fuller address.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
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
