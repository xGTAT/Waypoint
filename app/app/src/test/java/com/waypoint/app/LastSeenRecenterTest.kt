package com.waypoint.app

import com.waypoint.app.ui.screens.home.LastSeenRecenter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LastSeenRecenterTest {
    @Test fun hidden_on_first_open_in_the_last_seen_state() {
        assertFalse(LastSeenRecenter.visible(isLastSeenState = true, movedAway = false))
    }

    @Test fun hidden_outside_the_last_seen_state_even_after_a_pan() {
        assertFalse(LastSeenRecenter.visible(isLastSeenState = false, movedAway = true))
    }

    @Test fun shows_once_the_user_pans_away() {
        val away = LastSeenRecenter.movedAway(false, LastSeenRecenter.GESTURE_REASON)
        assertTrue(away)
        assertTrue(LastSeenRecenter.visible(isLastSeenState = true, movedAway = away))
    }

    @Test fun programmed_camera_moves_do_not_count_as_leaving() {
        // MapLibre OnCameraMoveStartedListener: REASON_DEVELOPER_ANIMATION = 2, REASON_API_ANIMATION = 3.
        assertFalse(LastSeenRecenter.movedAway(false, 2))
        assertFalse(LastSeenRecenter.movedAway(false, 3))
    }

    @Test fun once_away_later_animations_keep_it_away() {
        val away = LastSeenRecenter.movedAway(false, LastSeenRecenter.GESTURE_REASON)
        assertTrue(LastSeenRecenter.movedAway(away, 3))
    }
}
