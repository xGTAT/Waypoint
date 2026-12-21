package com.waypoint.app.ui.screens.places

import android.content.Context
import com.waypoint.app.data.model.PlaceDto
import com.waypoint.app.data.model.ProfileDto

/**
 * DEBUG BUILDS ONLY (BuildConfig.DEBUG is a compile-time false in release): a populated Places tab so the
 * screen can be looked at, and screenshotted, without an account, a backend or a calendar.
 *
 * "places_fixture" = true in the wp_debug_fixture prefs turns it on. Absent, false, or any release build
 * returns null and the real loading path runs. Nothing here is written to the account, the server, the
 * calendar or the delete queue, and no worker or network call runs while it is set.
 */
internal class PlacesFixture(val profile: ProfileDto, val places: List<PlaceDto>)

internal fun debugPlacesFixture(ctx: Context): PlacesFixture? {
    if (!com.waypoint.app.BuildConfig.DEBUG) return null
    val prefs = ctx.getSharedPreferences("wp_debug_fixture", Context.MODE_PRIVATE)
    if (!prefs.getBoolean("places_fixture", false)) return null
    return PlacesFixture(
        profile = ProfileDto(
            homeName = "Home",
            homeAddress = "Kothrud, Pune",
            homeLat = 18.5074,
            homeLng = 73.8077,
            defaultBufferMinutes = 15,
            defaultTravelMode = "car",
        ),
        places = listOf(
            PlaceDto("fx-college", "College", "Bibwewadi, Pune", 18.4719, 73.8670),
            PlaceDto("fx-office", "Office", "Baner, Pune", 18.5590, 73.7868),
            PlaceDto("fx-station", "Pune Railway Station", "Agarkar Nagar, Pune", 18.5290, 73.8744),
            PlaceDto("fx-club", "Sports club", "Karve Nagar, Pune", 18.4870, 73.8200),
        ),
    )
}
