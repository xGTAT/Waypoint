package com.waypoint.app

import com.waypoint.app.data.api.WaypointApi
import com.waypoint.app.data.repository.PreferencesRepository
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CategoryKeyScopeTest {
    private val keys = mutableListOf<String?>()

    private fun repo(): PreferencesRepository {
        val api = Proxy.newProxyInstance(WaypointApi::class.java.classLoader, arrayOf(WaypointApi::class.java)) { _, m, a ->
            if (m.name == "createCategory") { keys.add(a[0] as String?); throw RuntimeException("offline") }
            null
        } as WaypointApi
        return PreferencesRepository(api)
    }

    private fun attempt(r: PreferencesRepository) = runBlocking { runCatching { r.createCategory("Gym", 15) } }

    @Test fun failedCreateRetryReusesKey() {
        val r = repo(); attempt(r); attempt(r)
        assertEquals(keys[0], keys[1])
    }

    @Test fun signOutDropsUnfinishedKey() {
        val r = repo(); attempt(r); r.onSignOut(); attempt(r)
        assertNotEquals(keys[0], keys[1])
    }
}