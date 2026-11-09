package com.waypoint.app

import com.waypoint.app.ui.screens.home.LastLocation
import com.waypoint.app.ui.screens.home.LastSeenCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastSeenCacheTest {
    @Test fun encode_decode_round_trips() {
        val l = LastLocation(18.5204, 73.8567, 1762736400000L)
        assertEquals(l, LastSeenCache.decode(LastSeenCache.encode(l)))
    }

    @Test fun decode_rejects_garbage() {
        assertNull(LastSeenCache.decode(null))
        assertNull(LastSeenCache.decode(""))
        assertNull(LastSeenCache.decode("18.5,73.8"))
        assertNull(LastSeenCache.decode("x,73.8,123"))
        assertNull(LastSeenCache.decode("18.5,73.8,soon"))
        assertNull(LastSeenCache.decode("18.5,73.8,123,extra"))
    }

    @Test fun decode_rejects_out_of_range_coordinates() {
        assertNull(LastSeenCache.decode("91.0,73.8,123"))
        assertNull(LastSeenCache.decode("18.5,181.0,123"))
    }

    @Test fun live_fix_wins_over_cache() {
        val live = LastLocation(18.1, 73.1, 1L)
        val cached = LastLocation(18.2, 73.2, 2L)
        assertEquals(live, LastSeenCache.resolve(live, cached))
    }

    @Test fun cached_fix_stands_in_when_live_is_missing() {
        val cached = LastLocation(18.2, 73.2, 2L)
        assertEquals(cached, LastSeenCache.resolve(null, cached))
        assertNull(LastSeenCache.resolve(null, null))
    }
}
