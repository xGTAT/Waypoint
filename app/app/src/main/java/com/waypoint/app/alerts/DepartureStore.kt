package com.waypoint.app.alerts

import android.content.Context
import org.json.JSONObject

/** Where the user said they left from, for the rest of that day. */
data class Departure(
    val kind: String, val lat: Double?, val lng: Double?, val day: String,
    val destLat: Double? = null, val destLng: Double? = null,
)

object DepartureStore {
    private fun prefs(c: Context) = c.getSharedPreferences("leave_departures", Context.MODE_PRIVATE)

    fun put(c: Context, d: Departure): Boolean = prefs(c).edit().putString(
        "departure",
        JSONObject().put("kind", d.kind)
            .put("lat", d.lat ?: JSONObject.NULL).put("lng", d.lng ?: JSONObject.NULL)
            .put("day", d.day)
            .put("destLat", d.destLat ?: JSONObject.NULL).put("destLng", d.destLng ?: JSONObject.NULL).toString(),
    ).commit()

    fun get(c: Context): Departure? {
        val s = prefs(c).getString("departure", null) ?: return null
        val o = JSONObject(s)
        return Departure(
            o.getString("kind"),
            if (o.isNull("lat")) null else o.getDouble("lat"),
            if (o.isNull("lng")) null else o.getDouble("lng"),
            o.getString("day"),
            if (o.isNull("destLat")) null else o.getDouble("destLat"),
            if (o.isNull("destLng")) null else o.getDouble("destLng"),
        )
    }

    fun clear(c: Context) = prefs(c).edit().remove("departure").apply()
}
