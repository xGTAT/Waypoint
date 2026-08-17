package com.waypoint.app.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class CalendarEventDto(
    val id: String,
    val title: String?,
    @Json(name = "start_time") val startTime: String,
    @Json(name = "end_time") val endTime: String,
    @Json(name = "location_name") val locationName: String?,
    val latitude: Double?,
    val longitude: Double?,
    @Json(name = "category_name") val categoryName: String?,
    @Json(name = "buffer_minutes") val bufferMinutes: Int?,
    @Json(name = "block_id") val blockId: String?,
    @Json(name = "notif_scheduled") val notifScheduled: Boolean = false,
    @Json(name = "notif_sent") val notifSent: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SyncResponse(
    val message: String,
    @Json(name = "events_synced") val eventsSynced: Int,
)
