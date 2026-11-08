package com.waypoint.app.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class CalendarEventDto(
    val id: String,
    val title: String?,
    @Json(name = "start_time") val startTime: String,
    @Json(name = "end_time") val endTime: String,
    @Json(name = "location_name") val locationName: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    @Json(name = "place_id") val placeId: String? = null,
    @Json(name = "location_source") val locationSource: String? = null,
    @Json(name = "buffer_override_minutes") val bufferOverrideMinutes: Int? = null,
    @Json(name = "category_id") val categoryId: Int? = null,
    @Json(name = "category_name") val categoryName: String? = null,
    @Json(name = "buffer_minutes") val bufferMinutes: Int? = null,
    @Json(name = "block_id") val blockId: String? = null,
    @Json(name = "notif_scheduled") val notifScheduled: Boolean = false,
    @Json(name = "notif_sent") val notifSent: Boolean = false,
    @Json(name = "is_all_day") val isAllDay: Boolean = false,
    @Json(name = "travel_mode") val travelMode: String? = null,
)

@JsonClass(generateAdapter = true)
data class EventCreateRequest(
    val title: String,
    @Json(name = "start_time") val startTime: String,
    @Json(name = "end_time") val endTime: String,
    @Json(name = "place_id") val placeId: String? = null,
    @Json(name = "location_name") val locationName: String? = null,
    @Json(name = "category_id") val categoryId: Int? = null,
)

@JsonClass(generateAdapter = true)
data class SyncResponse(
    val message: String,
    @Json(name = "events_synced") val eventsSynced: Int,
)
