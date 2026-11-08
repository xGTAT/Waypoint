package com.waypoint.app.data.repository

import com.waypoint.app.data.api.WaypointApi
import com.waypoint.app.data.model.CategoryCreateRequest
import com.waypoint.app.data.model.CategoryDto
import com.waypoint.app.data.model.CategoryUpdateRequest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferencesRepository @Inject constructor(
    private val api: WaypointApi,
    private val saved: com.waypoint.app.data.SavedReadCache? = null,
) {
    private val listType=com.squareup.moshi.Types.newParameterizedType(List::class.java,CategoryDto::class.java)
    fun peekCategories(): List<CategoryDto>? = saved?.read("categories",listType)
    suspend fun getCategories(): List<CategoryDto> {
        val scope=saved?.scope()
        return api.getCategories().also { saved?.write("categories",listType,it,scope) }
    }

    /** One key per create intent: a retry of the same category reuses it, so the server returns the first result. */
    private val intent = com.waypoint.app.ui.screens.places.IntentKey()

    suspend fun createCategory(name: String, bufferMinutes: Int = 10): CategoryDto {
        val key = synchronized(this) { intent.keyFor("$name|$bufferMinutes") }
        val made = api.createCategory(
            key = key,
            body = CategoryCreateRequest(name = name, bufferMinutes = bufferMinutes),
        )
        synchronized(this) { intent.clear() }
        saved?.remove("categories")
        return made
    }

    /** Sign-out: an unfinished create key must not carry over to the next account. */
    fun onSignOut() { synchronized(this) { intent.clear() } }

    suspend fun updateCategory(categoryId: Int, bufferMinutes: Int): CategoryDto {
        return api.updateCategory(
            categoryId = categoryId,
            body = CategoryUpdateRequest(bufferMinutes = bufferMinutes),
        ).also { saved?.remove("categories") }
    }

    suspend fun deleteCategory(categoryId: Int) {
        api.deleteCategory(categoryId = categoryId)
        saved?.remove("categories")
    }
}
