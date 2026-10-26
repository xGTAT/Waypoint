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
import com.waypoint.app.BuildConfig
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.Point

/** Where the user is on the map. live = a current reading with the location permission on. Not live = the last place we saw them, kept on this device only. */
data class UserFix(val lat: Double, val lng: Double, val live: Boolean, val accuracyM: Float? = null) {
    /** Precise enough to show an exact point. Coarser readings show an area instead, never a pin that implies a street address. */
    val precise: Boolean get() = live && accuracyM != null && accuracyM <= PIN_MAX_ACCURACY_M
}

/** Thin pin only at this accuracy or better. Approximate-only (coarse) readings are typically 1 to 3 km and are drawn as an area. */
const val PIN_MAX_ACCURACY_M = 150f

/** A reading counts as current only when it is recent and reasonably precise. */
private const val MAX_AGE_MS = 120_000L
private const val MAX_ACCURACY_M = 3000f
private fun isCurrent(l: Location): Boolean {
    val age = (android.os.SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000L
    return age in 0..MAX_AGE_MS && l.hasAccuracy() && l.accuracy <= MAX_ACCURACY_M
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
    // A live fix stops counting once it is older than the limit: back to the last place we saw them, no pin.
    androidx.compose.runtime.LaunchedEffect(state.value) {
        val f = state.value
        if (f != null && f.live) {
            kotlinx.coroutines.delay(MAX_AGE_MS + 1_000L)
            if (state.value === f) state.value = stored(ctx)
        }
    }
    DisposableEffect(ctx) {
        // DEBUG BUILDS ONLY (BuildConfig.DEBUG is a compile-time false in release): a synthetic fix for renderer tests.
        // Set via run-as into the wp_debug_fixture prefs ("fix" = "lat,lng,accuracyM,delayMs"). Never stored as last-seen, never touches OS location.
        if (BuildConfig.DEBUG) {
            val raw = ctx.getSharedPreferences("wp_debug_fixture", Context.MODE_PRIVATE).getString("fix", null)
            val parts = raw?.split(",")?.map { it.trim().toDoubleOrNull() }
            if (parts != null && parts.size == 4 && parts.all { it != null }) {
                val h = android.os.Handler(Looper.getMainLooper())
                val run = Runnable { state.value = UserFix(parts[0]!!, parts[1]!!, true, parts[2]!!.toFloat()) }
                h.postDelayed(run, parts[3]!!.toLong())
                return@DisposableEffect onDispose { h.removeCallbacks(run) }
            }
        }
        val fine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val granted = fine || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) { state.value = stored(ctx); return@DisposableEffect onDispose {} }
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOfNotNull("fused", LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, if (fine) LocationManager.GPS_PROVIDER else null)
        // A reading the OS handed us that is not current is never shown as "last seen": only a place we saw live ourselves is.
        fun push(l: Location) {
            if (isCurrent(l)) {
                val f = UserFix(l.latitude, l.longitude, true, if (l.hasAccuracy()) l.accuracy else null)
                state.value = f; store(ctx, f)
            } else if (state.value?.live != true) state.value = stored(ctx)
        }
        providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }?.let(::push)
        val listener = LocationListener { push(it) }
        // Distance 0 so a first fresh reading arrives even when the user is standing still.
        providers.forEach { p -> runCatching { if (lm.isProviderEnabled(p)) lm.requestLocationUpdates(p, 10_000L, 0f, listener, Looper.getMainLooper()) } }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val exec = ContextCompat.getMainExecutor(ctx)
            providers.forEach { p -> runCatching { if (lm.isProviderEnabled(p)) lm.getCurrentLocation(p, null, exec) { l -> if (l != null) push(l) } } }
        }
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
    style.removeLayer("wp-me-l"); style.removeLayer("wp-me-area"); style.removeSource("wp-me"); runCatching { style.removeImage("wp-me-img") }
    if (fix == null || !fix.live) return
    style.addSource(GeoJsonSource("wp-me", Feature.fromGeometry(Point.fromLngLat(fix.lng, fix.lat))))
    if (fix.precise) {
        style.addImage("wp-me-img", pinBitmap(ctx, dark))
        style.addLayer(SymbolLayer("wp-me-l", "wp-me").withProperties(
            PropertyFactory.iconImage("wp-me-img"),
            PropertyFactory.iconAnchor("bottom"),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ))
    } else {
        // Approximate reading: a soft area the size of the uncertainty, no pin.
        val acc = (fix.accuracyM ?: MAX_ACCURACY_M).toDouble()
        val mPerPx0 = 78271.517 * Math.cos(Math.toRadians(fix.lat))
        val r0 = (acc / mPerPx0).toFloat()
        val tint = if (dark) "#FFFFFF" else "#111111"
        style.addLayer(CircleLayer("wp-me-area", "wp-me").withProperties(
            PropertyFactory.circleColor(tint),
            PropertyFactory.circleOpacity(0.12f),
            PropertyFactory.circleStrokeColor(tint),
            PropertyFactory.circleStrokeOpacity(0.35f),
            PropertyFactory.circleStrokeWidth(1f),
            PropertyFactory.circleRadius(
                Expression.interpolate(Expression.exponential(2f), Expression.zoom(),
                    Expression.stop(0, r0), Expression.stop(22, r0 * 4194304f))),
        ))
    }
}