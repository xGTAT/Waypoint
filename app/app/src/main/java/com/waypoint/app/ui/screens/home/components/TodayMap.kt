package com.waypoint.app.ui.screens.home.components

import androidx.compose.ui.graphics.luminance
import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.Box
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
fun TodayMap(lat: Double?, lng: Double?, modifier: Modifier = Modifier, usual: List<List<Double>> = emptyList(), alt: List<List<Double>> = emptyList(), sheetTopDp: Float = 260f) {
    // Preview and JVM-test seam: the real MapLibre view needs native libs that only exist on device.
    if (androidx.compose.ui.platform.LocalInspectionMode.current) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFE9E4DA)))
        return
    }
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val mapRef = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<org.maplibre.android.maps.MapLibreMap?>(null) }
    androidx.compose.runtime.LaunchedEffect(usual, alt, mapRef.value, sheetTopDp, dark) {
        val m = mapRef.value
        m?.getStyle { st -> drawRoutes(m, st, usual, alt, sheetTopDp, dark) }
    }
    val ctx: Context = LocalContext.current
    val fix = rememberUserFix().value
    val styleTick = remember { androidx.compose.runtime.mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(fix, mapRef.value, dark, styleTick.value) {
        val m = mapRef.value
        m?.getStyle { st -> drawMePin(ctx, st, fix, dark) }
    }
    val cameraDone = remember { androidx.compose.runtime.mutableStateOf(false) }
    val cameraLive = remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(fix, mapRef.value) {
        val m = mapRef.value ?: return@LaunchedEffect
        if (lat == null && fix != null && (!cameraDone.value || (fix.live && !cameraLive.value))) {
            cameraDone.value = true
            if (fix.live) cameraLive.value = true
            val dn = ctx.resources.displayMetrics.density
            m.setPadding(0, 0, 0, (sheetTopDp.coerceAtLeast(0f) * dn).toInt())
            m.moveCamera(org.maplibre.android.camera.CameraUpdateFactory.newLatLngZoom(LatLng(fix.lat, fix.lng), fixZoom(fix)))
        }
    }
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
                    mapView.addOnDidFinishLoadingStyleListener { styleTick.value = styleTick.value + 1 }
                    map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/liberty")) { st -> if (dark) darkenMapStyle(st) }
                    map.uiSettings.isAttributionEnabled = false
                    map.uiSettings.isLogoEnabled = false
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(lat ?: fix?.lat ?: 18.5204, lng ?: fix?.lng ?: 73.8567))
                        .zoom(if (lat != null) 14.0 else if (fix != null) fixZoom(fix) else 11.5).build()
                }
                mapView as View
            },
        )
        if (lat != null && usual.size < 2) Box(Modifier.align(Alignment.Center).padding(bottom = 36.dp)) {
            Text("\uD83D\uDCCD", fontSize = 30.sp)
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


/** Street level only for a precise live fix; an approximate or last-seen place is shown wider. */
private fun fixZoom(f: UserFix): Double = when {
    f.precise -> 15.0
    f.live -> 13.0
    else -> 12.5
}