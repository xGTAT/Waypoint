package com.waypoint.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.waypoint.app.data.model.PlaceDto
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34], application=android.app.Application::class)
class SavedReadCacheTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private var account: String?="one"
    private lateinit var cache:SavedReadCache
    private val places=listOf(PlaceDto("p","College",null,18.5,73.8))
    @Before fun setup() { cache=SavedReadCache(ctx) { account };cache.clear() }
    @Test fun processRecreationReadsSavedPlaces() {
        cache.write("places",SavedReadCache.PLACES,places)
        val recreated=SavedReadCache(ctx) { account }
        assertEquals(places,recreated.read<List<PlaceDto>>("places",SavedReadCache.PLACES))
    }
    @Test fun accountSwitchDoesNotReadAnotherAccountsPlaces() {
        cache.write("places",SavedReadCache.PLACES,places);account="two"
        assertNull(cache.read<List<PlaceDto>>("places",SavedReadCache.PLACES))
    }
    @Test fun signedOutReadsNothing() {
        cache.write("places",SavedReadCache.PLACES,places);account=null
        assertNull(cache.read<List<PlaceDto>>("places",SavedReadCache.PLACES))
    }
    @Test fun invalidatedInFlightReadCannotRefillDisk() {
        val scope=cache.scope();cache.clear();cache.write("places",SavedReadCache.PLACES,places,scope)
        assertNull(cache.read<List<PlaceDto>>("places",SavedReadCache.PLACES))
    }
    @Test fun accountChangedDuringFetchCannotWriteIntoNewAccount() {
        val scope=cache.scope();account="two";cache.write("places",SavedReadCache.PLACES,places,scope)
        assertNull(cache.read<List<PlaceDto>>("places",SavedReadCache.PLACES))
    }
}
