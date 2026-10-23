package com.waypoint.app.data.repository

import com.waypoint.app.data.api.WaypointApi
import com.waypoint.app.data.model.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlanRepository @Inject constructor(private val api: WaypointApi) {
    suspend fun range(days: Int = 14) = api.getRange(days)
    suspend fun profile() = api.getProfile()
    suspend fun places() = api.getPlaces()
    suspend fun search(q: String) = api.searchAddress(q)
    suspend fun setHome(name: String, address: String?, lat: Double, lng: Double) =
        api.setHome(HomeRequest(name, address, lat, lng))
    suspend fun setDefaultBuffer(min: Int) = api.setDefaultBuffer(BufferRequest(min))
    suspend fun addPlace(name: String, address: String?, lat: Double, lng: Double) =
        api.createPlace(PlaceRequest(name, address, lat, lng))
    suspend fun deletePlace(id: String) = api.deletePlace(id)
    suspend fun assignOne(eventId: String, placeId: String) =
        api.setEventLocation(eventId, EventLocationRequest(placeId))
    suspend fun assignAllWithTitle(placeId: String, title: String, onlyMissing: Boolean) =
        api.assignPlace(BulkAssignRequest(placeId, titleContains = title, onlyMissingLocation = onlyMissing)).updated
    suspend fun setBuffer(eventId: String, minutes: Int?) =
        api.setEventBuffer(eventId, BufferOverrideRequest(minutes))
    suspend fun plan(eventId: String) = api.getPlan(eventId)
    suspend fun postLocation(lat: Double, lng: Double) = api.postLocation(lat, lng)
    suspend fun sync() = api.syncCalendar()
}
