package com.waypoint.app

import com.waypoint.app.data.repository.PlanRepository
import com.waypoint.app.data.api.WaypointApi
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PlanCacheScopeTest {
    private var rangeCalls = 0
    private var duringFetch: (() -> Unit)? = null

    private fun repo(): PlanRepository {
        val api = Proxy.newProxyInstance(WaypointApi::class.java.classLoader, arrayOf(WaypointApi::class.java)) { _, m, _ ->
            if (m.name == "getRange") { rangeCalls++; duringFetch?.invoke(); emptyList<Any>() } else null
        } as WaypointApi
        return PlanRepository(api)
    }

    @Test fun secondReadUsesCache() = runBlocking {
        val r = repo()
        r.range(); r.range()
        assertEquals(1, rangeCalls)
    }

    @Test fun invalidateForcesRefetch() = runBlocking {
        val r = repo()
        r.range(); r.invalidate(); r.range()
        assertEquals(2, rangeCalls)
    }

    @Test fun readStartedBeforeSignOutDoesNotRefillCache() = runBlocking {
        val r = repo()
        duringFetch = { r.invalidate() }   // sign-out lands while the old account's request is in flight
        r.range()
        duringFetch = null
        r.range()                           // must hit the network again, not serve the old response
        assertEquals(2, rangeCalls)
    }
}