package com.waypoint.app

import com.waypoint.app.ui.screens.home.LastSeenCamera
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class LastSeenCameraTest {
    @Test fun collapsed_sheet_pads_out_everything_below_it() {
        // 2400px map with the sheet top at 1300px: the dot centers in the 1300px visible strip.
        assertArrayEquals(doubleArrayOf(0.0, 0.0, 0.0, 1100.0), LastSeenCamera.padding(2400, 1300f), 1e-9)
    }

    @Test fun sheet_fully_down_means_no_padding() {
        assertArrayEquals(doubleArrayOf(0.0, 0.0, 0.0, 0.0), LastSeenCamera.padding(2400, 2400f), 1e-9)
    }

    @Test fun sheet_past_the_map_still_means_no_padding() {
        assertArrayEquals(doubleArrayOf(0.0, 0.0, 0.0, 0.0), LastSeenCamera.padding(2400, 2600f), 1e-9)
    }

    @Test fun sheet_covering_everything_never_exceeds_the_map() {
        assertArrayEquals(doubleArrayOf(0.0, 0.0, 0.0, 2400.0), LastSeenCamera.padding(2400, 0f), 1e-9)
    }
}
