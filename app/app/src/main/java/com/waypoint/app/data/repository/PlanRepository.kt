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
class PlanRepository @Inject constructor(private val api: WaypointApi, private val saved: com.waypoint.app.data.SavedReadCache? = null) {

    private companion object { const val TTL_MS = 60_000L }

    /** Bumped by invalidate(); a read that began before it must not refill the cache. */
    @Volatile private var generation = 0

    /** Changes made on Week/Places invalidate Today on its next return. */
    val changeVersion: Int get() = generation
    private val rangeCache = HashMap<Int, Pair<Long, List<CalendarEventDto>>>()
    private var placesCache: Pair<Long, List<PlaceDto>>? = null
    private var profileCache: Pair<Long, ProfileDto>? = null

    private fun fresh(ts: Long) = System.currentTimeMillis() - ts < TTL_MS

    /** Atomic server-side delete of saved places and categories. Cached reads are dropped by the caller. */
    suspend fun deleteSavedData(confirm: String) = api.deleteSavedData(confirm)

    /** Drop cached reads after anything changes events, places or the profile. */
    fun invalidate() {
        saved?.clear()
        generation++
        rangeCache.clear()
        placesCache = null
        profileCache = null
    }

    /** Last cached list, fresh or stale, with no network call: a reopened tab draws it instantly while a stale cache refetches in the background. */
    fun peekRange(days: Int = 14): List<CalendarEventDto>? = rangeCache[days]?.second ?: saved?.read("range:$days", com.waypoint.app.data.SavedReadCache.EVENTS)

    fun peekPlaces(): List<PlaceDto>? = placesCache?.second ?: saved?.read("places", com.waypoint.app.data.SavedReadCache.PLACES)
    fun peekProfile(): ProfileDto? = profileCache?.second ?: saved?.read("profile", ProfileDto::class.java)

    suspend fun range(days: Int = 14, force: Boolean = false): List<CalendarEventDto> {
        if (!force) rangeCache[days]?.let { if (fresh(it.first)) return it.second }
        val gen0 = generation; val savedScope=saved?.scope(); val r = api.getRange(days)
        if (gen0 == generation) { rangeCache[days] = System.currentTimeMillis() to r; saved?.write("range:$days",com.waypoint.app.data.SavedReadCache.EVENTS,r,savedScope) }
        return r
    }

    suspend fun profile(force: Boolean = false): ProfileDto {
        if (!force) profileCache?.let { if (fresh(it.first)) return it.second }
        val gen0 = generation; val savedScope=saved?.scope(); val r = api.getProfile()
        if (gen0 == generation) { profileCache = System.currentTimeMillis() to r; saved?.write("profile",ProfileDto::class.java,r,savedScope) }
        return r
    }

    suspend fun places(force: Boolean = false): List<PlaceDto> {
        if (!force) placesCache?.let { if (fresh(it.first)) return it.second }
        val gen0 = generation; val savedScope=saved?.scope(); val r = api.getPlaces()
        if (gen0 == generation) { placesCache = System.currentTimeMillis() to r; saved?.write("places",com.waypoint.app.data.SavedReadCache.PLACES,r,savedScope) }
        return r
    }

    suspend fun search(q: String) = api.searchAddress(q)

    suspend fun setHome(name: String, address: String?, lat: Double, lng: Double) =
        api.setHome(HomeRequest(name, address, lat, lng)).also { p -> invalidate(); profileCache=System.currentTimeMillis() to p; saved?.write("profile",ProfileDto::class.java,p) }

    suspend fun setDefaultBuffer(min: Int) =
        api.setDefaultBuffer(BufferRequest(min)).also { p -> invalidate(); profileCache=System.currentTimeMillis() to p; saved?.write("profile",ProfileDto::class.java,p) }

    suspend fun addPlace(key: String, name: String, address: String?, lat: Double, lng: Double) =
        api.createPlace(key, PlaceRequest(name, address, lat, lng)).also { invalidate() }

    suspend fun deletePlace(id: String) = api.deletePlace(id).also { invalidate() }

    suspend fun assignOne(eventId: String, placeId: String) =
        api.setEventLocation(eventId, EventLocationRequest(placeId)).also { invalidate() }

    suspend fun assignAllWithTitle(placeId: String, title: String, onlyMissing: Boolean) =
        api.assignPlace(BulkAssignRequest(placeId, titleContains = title, onlyMissingLocation = onlyMissing))
            .also { invalidate() }.updated

    suspend fun clearPlace(eventId: String) = api.clearEventLocation(eventId).also { invalidate() }

    /** Manual event created in the app (long-press add). */
    suspend fun createEvent(title: String, startIso: String, endIso: String, placeId: String?, locationName: String?, categoryId: Int? = null) =
        api.createEvent(EventCreateRequest(title, startIso, endIso, placeId, locationName, categoryId)).also { invalidate() }

    suspend fun setEventCategory(eventId: String, categoryId: Int?) =
        api.setEventCategory(eventId, CategoryAssignRequest(categoryId)).also { invalidate() }

    suspend fun categories() = api.getCategories()

    /** Deletes in the app only; a Google event is tombstoned server-side so sync does not re-add it. */
    suspend fun deleteEvent(eventId: String) = api.deleteEvent(eventId).also { invalidate() }

    suspend fun setBuffer(eventId: String, minutes: Int?) =
        api.setEventBuffer(eventId, BufferOverrideRequest(minutes)).also { invalidate() }

    /** Live traffic leave time. Not cached here: the backend keeps one plan per event for a short window, so repeat reads are free. polyline = true also asks for the route geometry for the map. origin "home" plans from the saved home even when the phone location is fresh; "auto" (alerts) keeps the old rule. */
    suspend fun setPreferredMode(mode: String): ProfileDto {
        val p = api.setPreferredMode(PreferredModeRequest(mode)); invalidate(); profileCache=System.currentTimeMillis() to p; saved?.write("profile",ProfileDto::class.java,p); return p
    }
    suspend fun setEventMode(eventId: String, mode: String?) {
        api.setEventMode(eventId, EventModeRequest(mode)); invalidate()
    }
    suspend fun tripStart(eventId: String, at: String, observationId: String?) = api.tripStart(TripStartRequest(eventId, at, observationId))
    suspend fun tripOutcome(eventId: String, outcome: String) = api.tripOutcome(TripOutcomeRequest(eventId, outcome))

    suspend fun plan(eventId: String, polyline: Boolean = false, origin: String = "auto") = api.getPlan(eventId, polyline, origin)

    suspend fun postLocation(lat: Double, lng: Double, ageSeconds: Long? = null) = api.postLocation(lat, lng, ageSeconds)

    suspend fun sync() = api.syncCalendar().also { invalidate() }
}
