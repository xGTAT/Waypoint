package com.waypoint.app.ui.screens.home.components

import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource

private fun lineJson(pts: List<List<Double>>): String =
    "{\"type\":\"Feature\",\"properties\":{},\"geometry\":{\"type\":\"LineString\",\"coordinates\":[" +
        pts.joinToString(",") { "[${it[1]},${it[0]}]" } + "]}}"

private fun pinsJson(a: List<Double>, b: List<Double>): String =
    "{\"type\":\"FeatureCollection\",\"features\":[" +
        "{\"type\":\"Feature\",\"properties\":{\"k\":\"o\"},\"geometry\":{\"type\":\"Point\",\"coordinates\":[${a[1]},${a[0]}]}}," +
        "{\"type\":\"Feature\",\"properties\":{\"k\":\"d\"},\"geometry\":{\"type\":\"Point\",\"coordinates\":[${b[1]},${b[0]}]}}]}"

fun drawRoutes(map: MapLibreMap, style: Style, usual: List<List<Double>>, alt: List<List<Double>>, sheetTopDp: Float = 260f, dark: Boolean = false, more: List<List<List<Double>>> = emptyList(), single: List<Double>? = null) {
    drawRouteLayers(style, usual, alt, dark, more, single)
    easeToRoutes(map, usual, alt, sheetTopDp, more)
}

/** Rebuilds the route/pin sources and layers. Heavy (GeoJSON strings): call only when route data changes. */
fun drawRouteLayers(style: Style, usual: List<List<Double>>, alt: List<List<Double>>, dark: Boolean = false, more: List<List<List<Double>>> = emptyList(), single: List<Double>? = null, lastLocDot: Boolean = false) {
    listOf("wp-alt-l", "wp-usual-l", "wp-pins-l", "wp-more-pins-l", "wp-more-l").forEach { style.removeLayer(it) }
    listOf("wp-alt", "wp-usual", "wp-pins", "wp-more-pins", "wp-more").forEach { style.removeSource(it) }
    val ink = if (dark) "#F2F2F2" else "#211B17"
    // Every later destination with a real route line is drawn: one source holds all lines and all dots, so there is no count limit.
    // Two events at the same place share one route and one dot, so the dots are never more than the places.
    val extra = more.filter { it.size >= 2 }.distinctBy { "%.5f,%.5f".format(it.last()[0], it.last()[1]) }
    if (usual.size < 2 && extra.isEmpty()) {
        // One located event without a route: a dot anchored to its coordinates (replaces the old screen-centre emoji).
        if (single != null) {
            // The last-seen dot is dark-filled in dark theme (his pick from the mockup); the event dot keeps the route style.
            val fill = if (dark && lastLocDot) "#111111" else "#FFFFFF"
            style.addSource(GeoJsonSource("wp-pins", "{\"type\":\"Feature\",\"properties\":{},\"geometry\":{\"type\":\"Point\",\"coordinates\":[${single[1]},${single[0]}]}}"))
            style.addLayer(CircleLayer("wp-pins-l", "wp-pins").withProperties(
                PropertyFactory.circleRadius(8f), PropertyFactory.circleColor(fill),
                PropertyFactory.circleStrokeColor(ink), PropertyFactory.circleStrokeWidth(4f)))
        }
        return
    }
    if (alt.size >= 2 && usual.size >= 2) {
        style.addSource(GeoJsonSource("wp-alt", lineJson(alt)))
        style.addLayer(LineLayer("wp-alt-l", "wp-alt").withProperties(
            PropertyFactory.lineColor((if (dark) "#FF9A6B" else "#C94A1B")), PropertyFactory.lineWidth(4f),
            PropertyFactory.lineDasharray(arrayOf(2f, 2f)),
            PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")))
    }
    if (extra.isNotEmpty()) {
        style.addSource(GeoJsonSource("wp-more", "{\"type\":\"FeatureCollection\",\"features\":[" +
            extra.joinToString(",") { pts -> "{\"type\":\"Feature\",\"properties\":{},\"geometry\":{\"type\":\"LineString\",\"coordinates\":[" + pts.joinToString(",") { "[${it[1]},${it[0]}]" } + "]}}" } + "]}"))
        style.addLayer(LineLayer("wp-more-l", "wp-more").withProperties(
            PropertyFactory.lineColor(ink), PropertyFactory.lineWidth(4f),
            PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")))
        style.addSource(GeoJsonSource("wp-more-pins", "{\"type\":\"FeatureCollection\",\"features\":[" +
            // Destinations, plus (when there is no first-event route drawing its own start dot) the Home start taken from the returned
            // route polylines' first points, so Home gets the same ring dot as the destinations. Same-place starts share one dot.
            (extra.map { it.last() } + (if (usual.size < 2) extra.map { it.first() }.distinctBy { "%.5f,%.5f".format(it[0], it[1]) } else emptyList()))
                .joinToString(",") { d -> "{\"type\":\"Feature\",\"properties\":{},\"geometry\":{\"type\":\"Point\",\"coordinates\":[${d[1]},${d[0]}]}}" } + "]}"))
        style.addLayer(CircleLayer("wp-more-pins-l", "wp-more-pins").withProperties(
            PropertyFactory.circleRadius(7f), PropertyFactory.circleColor("#FFFFFF"),
            PropertyFactory.circleStrokeColor(ink), PropertyFactory.circleStrokeWidth(4f)))
    }
    if (usual.size >= 2) {
        style.addSource(GeoJsonSource("wp-usual", lineJson(usual)))
        style.addLayer(LineLayer("wp-usual-l", "wp-usual").withProperties(
            PropertyFactory.lineColor(ink), PropertyFactory.lineWidth(5f),
            PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")))
        style.addSource(GeoJsonSource("wp-pins", pinsJson(usual.first(), usual.last())))
        style.addLayer(CircleLayer("wp-pins-l", "wp-pins").withProperties(
            PropertyFactory.circleRadius(8f), PropertyFactory.circleColor("#FFFFFF"),
            PropertyFactory.circleStrokeColor(ink), PropertyFactory.circleStrokeWidth(4f)))
    }
}

/** Camera-only re-ease so the route stays above the sheet; cheap enough to run on sheet moves. */
fun easeToRoutes(map: MapLibreMap, usual: List<List<Double>>, alt: List<List<Double>>, sheetTopDp: Float = 260f, more: List<List<List<Double>>> = emptyList()) {
    val extra = more.filter { it.size >= 2 }.distinctBy { "%.5f,%.5f".format(it.last()[0], it.last()[1]) }
    easeCameraToRoutes(map, usual, alt, extra, sheetTopDp)
}

/**
 * Last-seen point: the same 600ms ease as everything else, but with the sheet's resting area
 * padded out of the viewport so the dot opens centered in the visible strip above the sheet
 * instead of at its edge. The padding lives on this camera position only; route framing (and the
 * single-event dot) keeps the plain center it already had.
 */
/** Centre the camera on [point] inside the strip above the sheet, so the dot is not hidden under it. */
fun easeToPoint(map: MapLibreMap, point: List<Double>, sheetTopDp: Float) {
    val dm = android.content.res.Resources.getSystem().displayMetrics
    val pad = com.waypoint.app.ui.screens.home.LastSeenCamera.padding(dm.heightPixels, sheetTopDp * dm.density)
    map.easeCamera(CameraUpdateFactory.newCameraPosition(
        CameraPosition.Builder().target(LatLng(point[0], point[1])).zoom(14.0).padding(pad).build()), 600)
}

private fun easeCameraToRoutes(map: MapLibreMap, usual: List<List<Double>>, alt: List<List<Double>>, extra: List<List<List<Double>>>, sheetTopDp: Float) {
    if (usual.size < 2 && extra.isEmpty()) return
    val b = LatLngBounds.Builder()
    (usual + alt + extra.flatten()).forEach { if (it.size >= 2) b.include(LatLng(it[0], it[1])) }
    val dn = android.content.res.Resources.getSystem().displayMetrics.density
    val hpx = android.content.res.Resources.getSystem().displayMetrics.heightPixels
    val top = maxOf((hpx * 0.11).toInt(), (96 * dn).toInt())
    val bot = minOf((hpx - sheetTopDp * dn + 24 * dn).toInt(), (hpx * 0.62).toInt()).coerceAtLeast((hpx * 0.1).toInt())
    map.easeCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 100, top, 100, bot), 600)
}


