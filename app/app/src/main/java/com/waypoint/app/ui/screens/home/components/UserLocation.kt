package com.waypoint.app.ui.screens.home.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.Point

/** Where the user is on the map. live = a current reading with the location permission on. Not live = the last place we saw them, kept on this device only. */
data class UserFix(val lat: Double, val lng: Double, val live: Boolean)

/** A reading counts as current only when it is recent and reasonably precise. */
private const val MAX_AGE_MS = 120_000L
private const val MAX_ACCURACY_M = 3000f
private fun isCurrent(l: Location): Boolean {
    val age = (android.os.SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000L
    return age in 0..MAX_AGE_MS && (!l.hasAccuracy() || l.accuracy <= MAX_ACCURACY_M)
}

private const val PREFS = "wp_map_last_seen"

private fun stored(ctx: Context): UserFix? {
    val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (!p.contains("lat") || !p.contains("lng")) return null
    return UserFix(p.getFloat("lat", 0f).toDouble(), p.getFloat("lng", 0f).toDouble(), false)
}

private fun store(ctx: Context, f: UserFix) {
    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("lat", f.lat.toFloat()).putFloat("lng", f.lng.toFloat()).apply()
}

/** Approximate location from the OS, only when the user already allowed it. Never asks, never sends anything off the device. */
@SuppressLint("MissingPermission")
@Composable
fun rememberUserFix(): State<UserFix?> {
    val ctx = LocalContext.current
    val state = remember { mutableStateOf(stored(ctx)) }
    DisposableEffect(ctx) {
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) { state.value = stored(ctx); return@DisposableEffect onDispose {} }
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        fun push(l: Location) { val f = UserFix(l.latitude, l.longitude, isCurrent(l)); state.value = f; if (f.live) store(ctx, f) }
        providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }?.let(::push)
        val listener = LocationListener { push(it) }
        providers.forEach { p -> runCatching { if (lm.isProviderEnabled(p)) lm.requestLocationUpdates(p, 15_000L, 25f, listener, Looper.getMainLooper()) } }
        onDispose { runCatching { lm.removeUpdates(listener) } }
    }
    return state
}

/** Thin pin: a round head on a hairline stem, drawn in the theme's contrast colour. Anchored at the stem tip. */
private fun pinBitmap(ctx: Context, dark: Boolean): Bitmap {
    val d = ctx.resources.displayMetrics.density
    val w = (22 * d).toInt(); val h = (44 * d).toInt()
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val body = if (dark) 0xFFFFFFFF.toInt() else 0xFF111111.toInt()
    val edge = if (dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val cx = w / 2f; val r = 8 * d; val cy = r + 2 * d
    p.color = edge; p.strokeWidth = 4 * d; c.drawLine(cx, cy, cx, h - 1f, p)
    c.drawCircle(cx, cy, r + 1.5f * d, p)
    p.color = body; p.strokeWidth = 2 * d; c.drawLine(cx, cy, cx, h - 1f, p)
    c.drawCircle(cx, cy, r, p)
    p.color = edge; c.drawCircle(cx, cy, 2.5f * d, p)
    return bmp
}

internal fun drawMePin(ctx: Context, style: Style, fix: UserFix?, dark: Boolean) {
    style.removeLayer("wp-me-l"); style.removeSource("wp-me"); runCatching { style.removeImage("wp-me-img") }
    if (fix == null || !fix.live) return
    style.addImage("wp-me-img", pinBitmap(ctx, dark))
    style.addSource(GeoJsonSource("wp-me", Feature.fromGeometry(Point.fromLngLat(fix.lng, fix.lat))))
    style.addLayer(SymbolLayer("wp-me-l", "wp-me").withProperties(
        PropertyFactory.iconImage("wp-me-img"),
        PropertyFactory.iconAnchor("bottom"),
        PropertyFactory.iconAllowOverlap(true),
        PropertyFactory.iconIgnorePlacement(true),
    ))
}
