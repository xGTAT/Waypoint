package com.waypoint.app.ui.screens.home.components

import androidx.compose.ui.graphics.luminance
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.LocateFixed as LuLocateFixed
import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/** Map layer for Today. Tiles come from OpenFreeMap (OpenStreetMap data); attribution is shown. */
@Composable
fun TodayMap(lat: Double?, lng: Double?, modifier: Modifier = Modifier, usual: List<List<Double>> = emptyList(), alt: List<List<Double>> = emptyList(), sheetTopDp: Float = 260f, more: List<List<List<Double>>> = emptyList(), lastLoc: List<Double>? = null) {
    // Preview and JVM-test seam: the real MapLibre view needs native libs that only exist on device.
    if (androidx.compose.ui.platform.LocalInspectionMode.current) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFE9E4DA)))
        return
    }
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val mapRef = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<org.maplibre.android.maps.MapLibreMap?>(null) }
    // Set when the user pans the map away from the opening view; the recenter button shows on top of it.
    val lastSeenMovedAway = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val inLastSeenState = lat == null && lastLoc != null && usual.size < 2 && more.isEmpty()
    // The map shows only event places and routes. It never reads or draws the phone's location (the "show my location" display was dropped).
    // Route layers rebuild only when route data changes. Sheet moves re-ease the camera only:
    // rebuilding every GeoJSON source per drag event (sheetTopDp was an effect key) churned the
    // main thread once live traffic returned real polylines and could hang the app.
    androidx.compose.runtime.LaunchedEffect(usual, alt, more, lat, lng, lastLoc, mapRef.value, dark) {
        val m = mapRef.value
        m?.getStyle { st ->
            // The dot: the event place when there is one, else the last-seen point in the quiet state.
            val isLastLoc = lat == null && lastLoc != null
            val single = if (lat != null && lng != null) listOf(lat, lng) else lastLoc
            drawRouteLayers(st, usual, alt, dark, more, single, isLastLoc)
            if (usual.size < 2 && more.isEmpty() && single != null) {
                // A single dot (an event's place, or the last-seen point) opens centered in the
                // visible strip above the sheet. A single event dot used to keep the plain
                // full-map center, which put it under the sheet's top edge - near the bottom of
                // the part of the map the user can actually see.
                easeToPoint(m, single, sheetTopDp)
                if (isLastLoc) lastSeenMovedAway.value = false
                if (com.waypoint.app.BuildConfig.DEBUG) {
                    val dm = android.content.res.Resources.getSystem().displayMetrics
                    val pad = com.waypoint.app.ui.screens.home.LastSeenCamera.padding(dm.heightPixels, sheetTopDp * dm.density)
                    android.util.Log.i(
                        "WaypointMap",
                        "single_dot_camera pad_bottom=${pad[3].toInt()} map_px=${dm.heightPixels} " +
                            "sheet_px=${(sheetTopDp * dm.density).toInt()}",
                    )
                }
            } else {
                easeToRoutes(m, usual, alt, sheetTopDp, more)
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(sheetTopDp) {
        val m = mapRef.value ?: return@LaunchedEffect
        // Moving the sheet changes the visible strip, so the single dot is re-centred in it too.
        val single = if (lat != null && lng != null) listOf(lat, lng) else lastLoc
        if (usual.size < 2 && more.isEmpty() && single != null) easeToPoint(m, single, sheetTopDp)
        else easeToRoutes(m, usual, alt, sheetTopDp, more)
    }
    val ctx: Context = LocalContext.current
    val styleTick = remember { androidx.compose.runtime.mutableStateOf(0) }
    val mapView = remember { MapLibre.getInstance(ctx); MapView(ctx) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, mapView) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_CREATE -> mapView.onCreate(null)
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            mapView.onCreate(null)
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        }
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                mapView.getMapAsync { map ->
                    mapRef.value = map
                    map.addOnCameraMoveStartedListener { reason ->
                        lastSeenMovedAway.value = com.waypoint.app.ui.screens.home.LastSeenRecenter.movedAway(lastSeenMovedAway.value, reason)
                    }
                    mapView.addOnDidFinishLoadingStyleListener { styleTick.value = styleTick.value + 1 }
                    map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/liberty")) { st -> if (dark) darkenMapStyle(st) }
                    map.uiSettings.isAttributionEnabled = false
                    map.uiSettings.isLogoEnabled = false
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(lat ?: lastLoc?.get(0) ?: 18.5204, lng ?: lastLoc?.get(1) ?: 73.8567))
                        .zoom(if (lat != null || lastLoc != null) 14.0 else 11.5).build()
                }
                mapView as View
            },
        )
        // The loaded state's sheet overlay eats map gestures, so zoom also gets explicit controls.
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = sheetTopDp.dp + 12.dp)) {
            listOf("+", "−").forEach { label ->
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 4.dp,
                    modifier = Modifier.padding(vertical = 3.dp).clickable {
                        val m = mapRef.value ?: return@clickable
                        m.animateCamera(if (label == "+") org.maplibre.android.camera.CameraUpdateFactory.zoomIn() else org.maplibre.android.camera.CameraUpdateFactory.zoomOut())
                    },
                ) { Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Text(label, fontSize = 20.sp) } }
            }
            // Back to the opening view (dot centered above the sheet, zoom 14). Only in the
            // last-seen state, and only once the user panned the camera away from it.
            androidx.compose.animation.AnimatedVisibility(
                visible = com.waypoint.app.ui.screens.home.LastSeenRecenter.visible(inLastSeenState, lastSeenMovedAway.value),
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.8f),
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.8f),
            ) {
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 4.dp,
                    modifier = Modifier.padding(vertical = 3.dp).clickable {
                        val m = mapRef.value ?: return@clickable
                        val pt = lastLoc ?: return@clickable
                        easeToPoint(m, pt, sheetTopDp)
                        lastSeenMovedAway.value = false
                    },
                ) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(
                            Lucide.LuLocateFixed,
                            contentDescription = "Back to your last seen place",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        Text(
            "OpenFreeMap  OpenMapTiles  OpenStreetMap contributors",
            Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 4.dp),
            style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = if (dark) Color(0xFFB0B0B0) else Color(0xFF444444),
        )
    }
}

/** Offline or failed load: the map stays visible and the message sits in a sheet over it. */
@Composable
fun ErrorWithMap(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        TodayMap(null, null, Modifier.fillMaxSize())
        androidx.compose.material3.Surface(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = (if (androidx.compose.material3.MaterialTheme.colorScheme.background.luminance() < 0.5f) androidx.compose.ui.graphics.Color(0xFF0D0D0D) else androidx.compose.ui.graphics.Color(0xFFFAF6F0)),
        ) { Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { content() } }
    }
}


