package com.waypoint.app.data.api

import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.CategoryCreateRequest
import com.waypoint.app.data.model.CategoryDto
import com.waypoint.app.data.model.CategoryUpdateRequest
import com.waypoint.app.data.model.GoogleTokenRequest
import com.waypoint.app.data.model.GoogleTokenResponse
import com.waypoint.app.data.model.SyncResponse
import com.waypoint.app.data.model.*
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.PUT
import retrofit2.http.Query
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Retrofit interface that mirrors the FastAPI backend endpoints.
 *
 * The Authorization header is injected automatically by the
 * [com.waypoint.app.di.AuthInterceptor] — no manual token passing needed.
 */
interface WaypointApi {

    // ── Auth ─────────────────────────────────────────────────
    @POST("/auth/save-google-token")
    suspend fun saveGoogleToken(
        @Body body: GoogleTokenRequest,
    ): GoogleTokenResponse

    // ── Calendar ─────────────────────────────────────────────
    @POST("/calendar/sync")
    suspend fun syncCalendar(): SyncResponse

    @GET("/calendar/events")
    suspend fun getTodaysEvents(@Query("tz_offset_min") tzOffsetMin: Int = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000): List<CalendarEventDto>

    @GET("/calendar/range")
    suspend fun getRange(
        @Query("days") days: Int = 14,
        @Query("needs_location") needsLocation: Boolean = false,
        @Query("tz_offset_min") tzOffsetMin: Int = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000,
    ): List<CalendarEventDto>

    @POST("/calendar/events")
    suspend fun createEvent(@Body body: EventCreateRequest): CalendarEventDto

    @DELETE("/calendar/events/{id}")
    suspend fun deleteEvent(@Path("id") id: String)

    @PUT("/calendar/events/{id}/location")
    suspend fun setEventLocation(@Path("id") id: String, @Body body: EventLocationRequest)

    @POST("/calendar/events/assign-place")
    suspend fun assignPlace(@Body body: BulkAssignRequest): AssignResultDto

    @DELETE("/calendar/events/{id}/location")
    suspend fun clearEventLocation(@Path("id") id: String)

    @PUT("/calendar/events/{id}/category")
    suspend fun setEventCategory(@Path("id") id: String, @Body body: CategoryAssignRequest)

    @PUT("/calendar/events/{id}/buffer")
    suspend fun setEventBuffer(@Path("id") id: String, @Body body: BufferOverrideRequest)

    // ── Profile and places ───────────────────────────────────
    @GET("/profile")
    suspend fun getProfile(): ProfileDto

    @PUT("/profile/home")
    suspend fun setHome(@Body body: HomeRequest): ProfileDto

    @PUT("/profile/buffer")
    suspend fun setDefaultBuffer(@Body body: BufferRequest): ProfileDto

    @GET("/places")
    suspend fun getPlaces(): List<PlaceDto>

    @POST("/places")
    suspend fun createPlace(@Header("Idempotency-Key") key: String, @Body body: PlaceRequest): PlaceDto

    @DELETE("/data/saved")
    suspend fun deleteSavedData(@Header("X-Confirm-Delete") confirm: String)

    @DELETE("/places/{id}")
    suspend fun deletePlace(@Path("id") id: String)

    @GET("/places/search")
    suspend fun searchAddress(@Query("q") q: String): List<GeocodeResultDto>

    // ── Dispatch ─────────────────────────────────────────────
    @PUT("/profile/travel-mode")
    suspend fun setPreferredMode(@Body body: PreferredModeRequest): ProfileDto
    @PUT("/calendar/events/{id}/travel-mode")
    suspend fun setEventMode(@Path("id") id: String, @Body body: EventModeRequest)
    @POST("/dispatch/trip-start")
    suspend fun tripStart(@Body body: TripStartRequest)
    @POST("/dispatch/trip-outcome")
    suspend fun tripOutcome(@Body body: TripOutcomeRequest)

    @GET("/dispatch/plan/{id}")
    suspend fun getPlan(@Path("id") id: String, @retrofit2.http.Query("polyline") polyline: Boolean, @retrofit2.http.Query("origin") origin: String): DispatchPlanDto

    @POST("/dispatch/location")
    suspend fun postLocation(@Query("lat") lat: Double, @Query("lng") lng: Double, @Query("age_s") ageSeconds: Long?)

    // ── Preferences ──────────────────────────────────────────
    @GET("/preferences/categories")
    suspend fun getCategories(): List<CategoryDto>

    @POST("/preferences/categories")
    suspend fun createCategory(
        @Header("Idempotency-Key") key: String? = null,
        @Body body: CategoryCreateRequest,
    ): CategoryDto

    @PATCH("/preferences/categories/{id}")
    suspend fun updateCategory(
        @Path("id") categoryId: Int,
        @Body body: CategoryUpdateRequest,
    ): CategoryDto

    @DELETE("/preferences/categories/{id}")
    suspend fun deleteCategory(
        @Path("id") categoryId: Int,
    )

    // ── Health ────────────────────────────────────────────────
    @GET("/health")
    suspend fun healthCheck(): Map<String, String>
}

