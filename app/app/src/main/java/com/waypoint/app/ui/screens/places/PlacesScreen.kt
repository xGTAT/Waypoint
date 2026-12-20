package com.waypoint.app.ui.screens.places

import com.waypoint.app.BuildConfig
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Bell as LuBell
import com.composables.icons.lucide.Check as LuCheck
import com.composables.icons.lucide.Clock as LuClock
import com.composables.icons.lucide.House as LuHouse
import com.composables.icons.lucide.LocateFixed as LuLocateFixed
import com.composables.icons.lucide.MapPin as LuMapPin
import com.composables.icons.lucide.Plus as LuPlus
import com.composables.icons.lucide.Server as LuServer
import com.composables.icons.lucide.Tag as LuTag
import com.composables.icons.lucide.Trash2 as LuTrash2
import com.composables.icons.lucide.TriangleAlert as LuTriangleAlert

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import com.waypoint.app.ui.design.*
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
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

private fun hasLocationPermission(ctx: android.content.Context): Boolean =
    androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
    androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED

@Composable
fun PlacesScreen(onOpenSettings: () -> Unit = {}, vm: PlacesViewModel = hiltViewModel()) {
    val st by vm.state.collectAsState()
    val pend by vm.pendingIds.collectAsState()
    val started by vm.startedIds.collectAsState()
    val ctx = LocalContext.current
    var target by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Target?>(null) }
    var notifOk by remember { mutableStateOf(Notifier.canNotify(ctx)) }
    var exactOk by remember { mutableStateOf(AlertScheduler.exactAllowed(ctx)) }
    var locOk by remember { mutableStateOf(hasLocationPermission(ctx)) }
    var startFromLoc by remember { mutableStateOf(com.waypoint.app.alerts.OriginModeStore.get(ctx)) }
    LifecycleResumeEffect(Unit) {
        notifOk = Notifier.canNotify(ctx); exactOk = AlertScheduler.exactAllowed(ctx)
        locOk = hasLocationPermission(ctx); startFromLoc = com.waypoint.app.alerts.OriginModeStore.get(ctx)
        onPauseOrDispose { }
    }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifOk = it }
    val askLoc = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        locOk = r.values.any { it }
        if (locOk) {
            com.waypoint.app.alerts.OriginModeStore.set(ctx, true); startFromLoc = true
            android.widget.Toast.makeText(ctx, "Trips will start from your current location.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    PlacesBody(
        st = st.copy(places = st.places.filter { it.id !in pend }), removed = st.places.filter { it.id in pend && it.id !in started }, onUndo = vm::undoDelete, notifOk = notifOk, exactOk = exactOk, locationOk = locOk, onOpenSettings = onOpenSettings,
        startFromLoc = startFromLoc, onToggleStartFromLoc = { on -> com.waypoint.app.alerts.OriginModeStore.set(ctx, on); startFromLoc = on },
        onAskNotif = { if (Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) },
        onAskExact = {
            if (Build.VERSION.SDK_INT >= 31) ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
        },
        onAskLocation = { askLoc.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
        onBufferChosen = vm::setDefaultBuffer, onDelete = vm::deletePlace,
        onChangeHome = { target = Target.HOME; vm.clearResults() },
        onAddPlace = { target = Target.PLACE; vm.clearResults() },
        onRetry = { vm.load() }, serverCard = { ServerCard() },
    )

    target?.let { t ->
        SearchDialog(t, st.results, st.searching, st.searchAttempted, st.error, onSearch = vm::search, onDismiss = { target = null; vm.clearResults() }) { r, name ->
            if (t == Target.HOME) vm.setHome(r, name.ifBlank { "Home" }) else vm.addPlace(r, name.ifBlank { r.displayName.substringBefore(",") })
            target = null
        }
    }
}

/**
 * The in-app server address editor. Debug builds only: a release APK talks to the one backend
 * baked in at build time, so there is nothing for a user to edit and nothing to point elsewhere.
 */
@Composable
private fun ServerCard() {
    if (!BuildConfig.DEBUG) return
    var showServer by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    SetupCard(Modifier.padding(0.dp)) {
        SetupRow(Lucide.LuServer, "Server", "Waypoint backend on your computer", divider = false, onClick = { showServer = true }) { Chevron() }
    }
    if (showServer) com.waypoint.app.ui.screens.common.ServerAddressDialog(onDismiss = { showServer = false })
}

/** Places and alerts, as drawn in the approved Setup mockup. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun PlacesBody(
    st: PlacesState, notifOk: Boolean, exactOk: Boolean, locationOk: Boolean = false,
    startFromLoc: Boolean = true, onToggleStartFromLoc: (Boolean) -> Unit = {},
    onAskNotif: () -> Unit, onAskExact: () -> Unit, onAskLocation: () -> Unit,
    onBufferChosen: (Int) -> Unit, onDelete: (String) -> Unit, removed: List<com.waypoint.app.data.model.PlaceDto> = emptyList(), onUndo: (String) -> Unit = {}, onChangeHome: () -> Unit, onAddPlace: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onRetry: () -> Unit = {},
    serverCard: @Composable () -> Unit,
) {
    var buf by remember(st.profile.defaultBufferMinutes) { mutableFloatStateOf(st.profile.defaultBufferMinutes.toFloat()) }
    
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
        ScreenHeader("Setup", "Places and alerts")
        if (!st.loaded && st.error == null) com.waypoint.app.ui.screens.home.components.PlacesListSkeleton()
        st.error?.let { Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text(it, Modifier.weight(1f), color = MaterialTheme.colorScheme.error); if (!st.loaded) androidx.compose.material3.TextButton(onClick = onRetry) { Text("Retry") } } }
        if (st.loaded) SetupCard {
            SetupRow(Lucide.LuHouse, st.profile.homeName ?: "Home", st.profile.homeAddress ?: (if (st.loaded) "Not set. Needed to estimate your trips." else if (st.error != null) "Could not load your places." else "Loading..."),
                onClick = onChangeHome) { Chevron() }
            st.places.forEach { p ->
                SetupRow(Lucide.LuMapPin, p.name, p.address ?: "${p.lat}, ${p.lng}", onClick = { onDelete(p.id) }) {
                    Icon(Lucide.LuTrash2, "Delete ${p.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth().clickable(onClick = onAddPlace).padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(Lucide.LuPlus)
                Spacer(Modifier.width(14.dp))
                Text("Add a place", style = WpType.rowTitle, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (!st.loaded && st.error == null) com.waypoint.app.ui.screens.home.components.ArriveEarlySkeleton()
        if (st.loaded) SetupCard {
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
            SetupRow(Lucide.LuBell, "Notifications", if (notifOk) "On" else "Off, so you will not be told when to leave",
                onClick = if (notifOk) null else onAskNotif) {
                if (notifOk) Icon(Lucide.LuCheck, "On", tint = MaterialTheme.colorScheme.tertiary.copy(alpha = 1f))
                else Icon(Lucide.LuTriangleAlert, "Off", tint = MaterialTheme.colorScheme.primary)
            }
            SetupRow(Lucide.LuClock, "Exact timing", if (exactOk) "Allowed. Alerts are scheduled for the exact time." else "Not allowed. Alerts may arrive later than planned. Tap to change.",
                onClick = if (exactOk) null else onAskExact) {
                if (exactOk) Icon(Lucide.LuCheck, "On", tint = MaterialTheme.colorScheme.tertiary.copy(alpha = 1f))
                else Icon(Lucide.LuTriangleAlert, "Off", tint = MaterialTheme.colorScheme.primary)
            }
            SetupRow(Lucide.LuLocateFixed, "Start from my location",
                if (locationOk && startFromLoc) "Trips start from your current location" else "Otherwise trips start from home", divider = false) {
                WpSwitch(locationOk && startFromLoc) { want ->
                    when (com.waypoint.app.alerts.OriginPolicy.onToggle(want, locationOk)) {
                        com.waypoint.app.alerts.OriginPolicy.ToggleAction.TURN_ON -> onToggleStartFromLoc(true)
                        com.waypoint.app.alerts.OriginPolicy.ToggleAction.ASK_PERMISSION -> onAskLocation()
                        com.waypoint.app.alerts.OriginPolicy.ToggleAction.TURN_OFF -> onToggleStartFromLoc(false)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        SetupCard {
            SetupRow(Lucide.LuTag, "Event categories and account", "Category buffers, sign out", divider = false, onClick = onOpenSettings) { Chevron() }
        }
        Spacer(Modifier.height(14.dp))
        if (com.waypoint.app.BuildConfig.DEBUG) Box(Modifier.padding(horizontal = 16.dp)) { serverCard() }
        Spacer(Modifier.height(24.dp))
    }
        removed.lastOrNull()?.let { p -> Snackbar(modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }, action = { TextButton(onClick = { onUndo(p.id) }) { Text("Undo") } }) { Text("Removed ${p.name}") } }
    }
    
}

@Composable
@android.annotation.SuppressLint("MissingPermission")
internal fun SearchDialog(
    t: Target, results: List<GeocodeResultDto>, searching: Boolean, attempted: Boolean, error: String?,
    onSearch: (String) -> Unit, onDismiss: () -> Unit, onPick: (GeocodeResultDto, String) -> Unit,
) {
    val ctx = LocalContext.current
    var q by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var name by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(if (t == Target.HOME) "Home" else "") }
    var locationError by remember { mutableStateOf<String?>(null) }
    var locating by remember { mutableStateOf(false) }
    var resumeLocation by remember { mutableStateOf(false) }
    var deniedPermanently by remember { mutableStateOf(false) }
    val lm = remember { ctx.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager }
    val scope = rememberCoroutineScope()
    fun locate() {
        if (locating) return
        locating = true; locationError = null
        scope.launch {
            try {
                val loc = kotlinx.coroutines.withTimeout(20000) {
                    kotlinx.coroutines.suspendCancellableCoroutine<android.location.Location> { cont ->
                        val signal = android.os.CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        val provider = if (lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)) android.location.LocationManager.GPS_PROVIDER else android.location.LocationManager.NETWORK_PROVIDER
                        if (android.os.Build.VERSION.SDK_INT >= 30) {
                            lm.getCurrentLocation(provider, signal, ctx.mainExecutor) { fix ->
                                if(cont.isActive) { if(fix!=null) cont.resumeWith(Result.success(fix)) else cont.resumeWith(Result.failure(IllegalStateException("No fix"))) }
                            }
                        } else {
                            val listener = object: android.location.LocationListener {
                                override fun onLocationChanged(fix:android.location.Location) { lm.removeUpdates(this); if(cont.isActive) cont.resumeWith(Result.success(fix)) }
                                override fun onProviderEnabled(p:String) {}
                                override fun onProviderDisabled(p:String) {}
                                @Deprecated("Android legacy callback") override fun onStatusChanged(p:String?,s:Int,b:android.os.Bundle?) {}
                            }
                            lm.requestSingleUpdate(provider,listener,android.os.Looper.getMainLooper())
                            cont.invokeOnCancellation { lm.removeUpdates(listener) }
                        }
                    }
                }
                onPick(GeocodeResultDto("Current location",loc.latitude,loc.longitude),name)
            } catch(e:kotlinx.coroutines.CancellationException) {
                if(e is kotlinx.coroutines.TimeoutCancellationException) locationError="Couldn't get a location yet. Try again outdoors, or search an address." else throw e
            } catch(e:Exception) { locationError="Couldn't get your location. Check location is on, or search an address." }
            finally { locating=false }
        }
    }
    val enableLocation = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if(resumeLocation && androidx.core.location.LocationManagerCompat.isLocationEnabled(lm) && hasLocationPermission(ctx)) { resumeLocation=false; locate() }
        else { resumeLocation=false; locationError="Location is off. Turn it on or search an address." }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if(grants.values.any { it }) {
            if(androidx.core.location.LocationManagerCompat.isLocationEnabled(lm)) locate() else { resumeLocation=true; enableLocation.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        } else {
            val activity=ctx as? android.app.Activity
            deniedPermanently=activity!=null && !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity,Manifest.permission.ACCESS_COARSE_LOCATION)
            locationError=if(deniedPermanently) "Location wasn't allowed. Open app settings to enable it, or search an address." else "Location wasn't allowed. Tap again to allow it, or search an address."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (t == Target.HOME) "Set home" else "Add a place") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t == Target.PLACE) OutlinedTextField(name, { name = it }, label = { Text("Name (e.g. College)") }, singleLine = true)
                OutlinedTextField(q, { q = it }, label = { Text("Search address") }, singleLine = true,
                    trailingIcon = { TextButton(onClick = { onSearch(q) }) { Text("Search") } })
                OutlinedButton(enabled=!locating, onClick = {
                    locationError=null
                    if(!hasLocationPermission(ctx)) permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
                    else if(!androidx.core.location.LocationManagerCompat.isLocationEnabled(lm)) { resumeLocation=true; enableLocation.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                    else locate()
                }) { Icon(Lucide.LuLocateFixed,null,Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if(locating) "Finding location..." else "Use current location") }
                locationError?.let { Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium) }
                if(deniedPermanently) TextButton(onClick={ ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:${ctx.packageName}"))) }) { Text("Open app settings") }
                if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                if (!searching && error == null && attempted && results.isEmpty())
                    Text("No matches. Try a fuller address.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(results) { r ->
                        Text(r.displayName, Modifier.fillMaxWidth().clickable { onPick(r, name) }.minimumInteractiveComponentSize(),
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
