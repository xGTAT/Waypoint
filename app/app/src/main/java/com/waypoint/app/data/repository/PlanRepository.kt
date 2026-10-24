package com.waypoint.app.data.repository

import com.waypoint.app.data.api.WaypointApi
import com.waypoint.app.data.model.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Read-through cache so re-opening a tab is instant instead of re-fetching
 * events, places and profile every time. Entries live for [TTL_MS]; any
 * mutation or calendar sync clears them. Worst case a stale list shows
 * for one minute; live traffic plans are never cached.
 */
@Singleton
class PlanRepository @Inject constructor(private val api: WaypointApi) {

    private companion object { const val TTL_MS = 60_000L }

    private val rangeCache = HashMap<Int, Pair<Long, List<CalendarEventDto>>>()
    private var placesCache: Pair<Long, List<PlaceDto>>? = null
    private var profileCache: Pair<Long, ProfileDto>? = null

    private fun fresh(ts: Long) = System.currentTimeMillis() - ts < TTL_MS

    /** Drop cached reads after anything changes events, places or the profile. */
    fun invalidate() {
        rangeCache.clear()
        placesCache = null
        profileCache = null
    }

    suspend fun range(days: Int = 14, force: Boolean = false): List<CalendarEventDto> {
        if (!force) rangeCache[days]?.let { if (fresh(it.first)) return it.second }
        val r = api.getRange(days)
        rangeCache[days] = System.currentTimeMillis() to r
        return r
    }

    suspend fun profile(force: Boolean = false): ProfileDto {
        if (!force) profileCache?.let { if (fresh(it.first)) return it.second }
        val r = api.getProfile()
        profileCache = System.currentTimeMillis() to r
        return r
    }

    suspend fun places(force: Boolean = false): List<PlaceDto> {
        if (!force) placesCache?.let { if (fresh(it.first)) return it.second }
        val r = api.getPlaces()
        placesCache = System.currentTimeMillis() to r
        return r
    }

    suspend fun search(q: String) = api.searchAddress(q)

    suspend fun setHome(name: String, address: String?, lat: Double, lng: Double) =
        api.setHome(HomeRequest(name, address, lat, lng)).also { invalidate() }

    suspend fun setDefaultBuffer(min: Int) =
        api.setDefaultBuffer(BufferRequest(min)).also { invalidate() }

    suspend fun addPlace(name: String, address: String?, lat: Double, lng: Double) =
        api.createPlace(PlaceRequest(name, address, lat, lng)).also { invalidate() }

    suspend fun deletePlace(id: String) = api.deletePlace(id).also { invalidate() }

    suspend fun assignOne(eventId: String, placeId: String) =
        api.setEventLocation(eventId, EventLocationRequest(placeId)).also { invalidate() }

    suspend fun assignAllWithTitle(placeId: String, title: String, onlyMissing: Boolean) =
        api.assignPlace(BulkAssignRequest(placeId, titleContains = title, onlyMissingLocation = onlyMissing))
            .also { invalidate() }.updated

    suspend fun setBuffer(eventId: String, minutes: Int?) =
        api.setEventBuffer(eventId, BufferOverrideRequest(minutes)).also { invalidate() }

    /** Live traffic leave time: deliberately never cached. */
    suspend fun plan(eventId: String) = api.getPlan(eventId)

    suspend fun postLocation(lat: Double, lng: Double) = api.postLocation(lat, lng)

    suspend fun sync() = api.syncCalendar().also { invalidate() }
}
