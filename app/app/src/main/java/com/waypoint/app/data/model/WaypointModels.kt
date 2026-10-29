package com.waypoint.app.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ProfileDto(
    @Json(name = "home_name") val homeName: String? = null,
    @Json(name = "home_address") val homeAddress: String? = null,
    @Json(name = "home_lat") val homeLat: Double? = null,
    @Json(name = "home_lng") val homeLng: Double? = null,
    @Json(name = "default_buffer_minutes") val defaultBufferMinutes: Int = 10,
)

@JsonClass(generateAdapter = true)
data class HomeRequest(val name: String, val address: String?, val lat: Double, val lng: Double)

@JsonClass(generateAdapter = true)
data class BufferRequest(@Json(name = "default_buffer_minutes") val defaultBufferMinutes: Int)

@JsonClass(generateAdapter = true)
data class PlaceDto(val id: String, val name: String, val address: String?, val lat: Double, val lng: Double)

@JsonClass(generateAdapter = true)
data class PlaceRequest(val name: String, val address: String?, val lat: Double, val lng: Double)

@JsonClass(generateAdapter = true)
data class GeocodeResultDto(@Json(name = "display_name") val displayName: String, val lat: Double, val lng: Double)

@JsonClass(generateAdapter = true)
data class EventLocationRequest(@Json(name = "place_id") val placeId: String)

@JsonClass(generateAdapter = true)
data class BulkAssignRequest(
    @Json(name = "place_id") val placeId: String,
    @Json(name = "event_ids") val eventIds: List<String>? = null,
    @Json(name = "title_contains") val titleContains: String? = null,
    @Json(name = "only_missing_location") val onlyMissingLocation: Boolean = true,
)

// buffer_override_minutes = null clears the override, so it must be serialised explicitly.
@JsonClass(generateAdapter = true)
data class BufferOverrideRequest(@Json(name = "buffer_override_minutes") val bufferOverrideMinutes: Int?)

// category_id = null clears the event's category, so it must be serialised explicitly.
@JsonClass(generateAdapter = true)
data class CategoryAssignRequest(@Json(name = "category_id") val categoryId: Int?)

@JsonClass(generateAdapter = true)
data class AssignResultDto(val updated: Int)

@JsonClass(generateAdapter = true)
data class RouteSummaryDto(
    val polyline: List<List<Double>>? = null,
    val label: String,
    @Json(name = "distance_m") val distanceM: Int,
    @Json(name = "travel_minutes") val travelMinutes: Int,
    @Json(name = "free_flow_minutes") val freeFlowMinutes: Int,
    @Json(name = "traffic_delay_minutes") val trafficDelayMinutes: Int,
    val congested: Boolean,
    @Json(name = "maps_url") val mapsUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class DispatchPlanDto(
    @Json(name = "event_id") val eventId: String,
    val title: String?,
    @Json(name = "event_start") val eventStart: String,
    val origin: String,
    @Json(name = "buffer_minutes") val bufferMinutes: Int,
    @Json(name = "buffer_source") val bufferSource: String = "general",
    @Json(name = "leave_at") val leaveAt: String,
    val state: String,
    val usual: RouteSummaryDto,
    val alternative: RouteSummaryDto? = null,
    val message: String,
    @Json(name = "computed_at") val computedAt: String,
)

