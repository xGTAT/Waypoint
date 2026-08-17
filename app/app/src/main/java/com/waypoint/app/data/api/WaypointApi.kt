package com.waypoint.app.data.api

import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.CategoryCreateRequest
import com.waypoint.app.data.model.CategoryDto
import com.waypoint.app.data.model.CategoryUpdateRequest
import com.waypoint.app.data.model.GoogleTokenRequest
import com.waypoint.app.data.model.GoogleTokenResponse
import com.waypoint.app.data.model.SyncResponse
import retrofit2.http.Body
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
    suspend fun getTodaysEvents(): List<CalendarEventDto>

    // ── Preferences ──────────────────────────────────────────
    @GET("/preferences/categories")
    suspend fun getCategories(): List<CategoryDto>

    @POST("/preferences/categories")
    suspend fun createCategory(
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
