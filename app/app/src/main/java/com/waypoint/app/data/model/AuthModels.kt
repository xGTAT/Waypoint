package com.waypoint.app.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GoogleTokenRequest(
    @Json(name = "provider_refresh_token")
    val providerRefreshToken: String? = null,
    @Json(name = "server_auth_code")
    val serverAuthCode: String? = null,
)

@JsonClass(generateAdapter = true)
data class GoogleTokenResponse(
    val message: String = "Google Calendar token saved successfully.",
)
