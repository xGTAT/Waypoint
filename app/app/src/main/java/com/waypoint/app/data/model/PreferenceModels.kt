package com.waypoint.app.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class CategoryDto(
    val id: Int,
    val name: String,
    @Json(name = "buffer_minutes") val bufferMinutes: Int,
    @Json(name = "is_default") val isDefault: Boolean,
)

@JsonClass(generateAdapter = true)
data class CategoryCreateRequest(
    val name: String,
    @Json(name = "buffer_minutes") val bufferMinutes: Int = 10,
)

@JsonClass(generateAdapter = true)
data class CategoryUpdateRequest(
    @Json(name = "buffer_minutes") val bufferMinutes: Int,
)
