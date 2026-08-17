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
) {
    suspend fun getCategories(): List<CategoryDto> {
        return api.getCategories()
    }

    suspend fun createCategory(name: String, bufferMinutes: Int = 10): CategoryDto {
        return api.createCategory(
            body = CategoryCreateRequest(name = name, bufferMinutes = bufferMinutes),
        )
    }

    suspend fun updateCategory(categoryId: Int, bufferMinutes: Int): CategoryDto {
        return api.updateCategory(
            categoryId = categoryId,
            body = CategoryUpdateRequest(bufferMinutes = bufferMinutes),
        )
    }

    suspend fun deleteCategory(categoryId: Int) {
        api.deleteCategory(categoryId = categoryId)
    }
}
