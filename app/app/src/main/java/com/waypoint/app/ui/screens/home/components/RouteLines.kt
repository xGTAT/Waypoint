package com.waypoint.app.ui.screens.home.components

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

fun drawRoutes(map: MapLibreMap, style: Style, usual: List<List<Double>>, alt: List<List<Double>>, sheetTopDp: Float = 260f, dark: Boolean = false) {
    listOf("wp-alt-l", "wp-usual-l", "wp-pins-l").forEach { style.removeLayer(it) }
    listOf("wp-alt", "wp-usual", "wp-pins").forEach { style.removeSource(it) }
    if (usual.size < 2) return
    if (alt.size >= 2) {
        style.addSource(GeoJsonSource("wp-alt", lineJson(alt)))
        style.addLayer(LineLayer("wp-alt-l", "wp-alt").withProperties(
            PropertyFactory.lineColor((if (dark) "#FF9A6B" else "#C94A1B")), PropertyFactory.lineWidth(4f),
            PropertyFactory.lineDasharray(arrayOf(2f, 2f)),
            PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")))
    }
    style.addSource(GeoJsonSource("wp-usual", lineJson(usual)))
    style.addLayer(LineLayer("wp-usual-l", "wp-usual").withProperties(
        PropertyFactory.lineColor((if (dark) "#D9D3FF" else "#2A2640")), PropertyFactory.lineWidth(5f),
        PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")))
    style.addSource(GeoJsonSource("wp-pins", pinsJson(usual.first(), usual.last())))
    style.addLayer(CircleLayer("wp-pins-l", "wp-pins").withProperties(
        PropertyFactory.circleRadius(8f), PropertyFactory.circleColor("#FFFFFF"),
        PropertyFactory.circleStrokeColor((if (dark) "#D9D3FF" else "#2A2640")), PropertyFactory.circleStrokeWidth(4f)))
    val b = LatLngBounds.Builder()
    (usual + alt).forEach { b.include(LatLng(it[0], it[1])) }
    val dn = android.content.res.Resources.getSystem().displayMetrics.density
    val hpx = android.content.res.Resources.getSystem().displayMetrics.heightPixels
    val top = maxOf((hpx * 0.11).toInt(), (96 * dn).toInt())
    val bot = minOf((hpx - sheetTopDp * dn + 24 * dn).toInt(), (hpx * 0.62).toInt()).coerceAtLeast((hpx * 0.1).toInt())
    map.easeCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 100, top, 100, bot), 600)
}
