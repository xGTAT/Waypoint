package com.waypoint.app

import com.waypoint.app.alerts.AlarmKind
import com.waypoint.app.alerts.AlertPolicy
import com.waypoint.app.alerts.CleanupState
import com.waypoint.app.alerts.FireAction
import com.waypoint.app.alerts.LegacyAlarmCleanup
import com.waypoint.app.alerts.StoredAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPolicyTest {
    private val now = 10_000_000L
    private fun alert(leaveAt: Long, start: Long = leaveAt + 1_800_000L) =
        StoredAlert("e1", "t", leaveAt, start, leaveAt, 10, 20, 0, 0, null, "home")

    // commit failure
    @Test fun failed_commit_is_not_persisted() = assertFalse(AlertPolicy.persisted { false })
    @Test fun throwing_commit_is_not_persisted() = assertFalse(AlertPolicy.persisted { throw IllegalStateException("disk") })
    @Test fun good_commit_is_persisted() = assertTrue(AlertPolicy.persisted { true })

    // pending recovery
    @Test fun pending_marker_requests_an_immediate_run() {
        var ran = 0
        assertTrue(AlertPolicy.recoverIfInterrupted(true) { ran++ })
        assertEquals(1, ran)
    }
    @Test fun no_marker_does_not_run() {
        var ran = 0
        assertFalse(AlertPolicy.recoverIfInterrupted(false) { ran++ })
        assertEquals(0, ran)
    }

    private class FakeState(var epoch: Int = 0, var pending: Boolean = false) : CleanupState {
        override fun epochDone() = epoch
        override fun pending() = pending
        override fun setPending(v: Boolean): Boolean { pending = v; return true }
        override fun setEpochDone(e: Int): Boolean { epoch = e; return true }
    }

    @Test fun interruption_between_cancel_and_rearm_keeps_marker_and_next_run_finishes() {
        val s = FakeState()
        var cancels = 0; var rearms = 0
        val first = LegacyAlarmCleanup.run(s, 34, { cancels++ }, { throw RuntimeException("killed") })
        assertFalse(first)
        assertTrue(s.pending)
        assertTrue(LegacyAlarmCleanup.run(s, 34, { cancels++ }, { rearms++ }))
        assertEquals(2, cancels); assertEquals(1, rearms)
        assertFalse(s.pending); assertEquals(LegacyAlarmCleanup.EPOCH, s.epoch)
    }

    // recheck restoration
    @Test fun future_leave_restores_leave_and_recheck() {
        val plan = AlertPolicy.rearmPlan(alert(now + 3_600_000L), now)
        assertEquals(listOf(AlarmKind.LEAVE, AlarmKind.RECHECK, AlarmKind.READY), plan.map { it.kind })
        assertEquals(now + 3_600_000L - 600_000L, plan[1].atMs)
    }
    @Test fun leave_within_ten_minutes_has_no_recheck() {
        assertEquals(listOf(AlarmKind.LEAVE), AlertPolicy.rearmPlan(alert(now + 300_000L), now).map { it.kind })
    }
    @Test fun past_leave_is_not_rearmed() = assertTrue(AlertPolicy.rearmPlan(alert(now - 1L), now).isEmpty())

    // have-you-left nagging
    @Test fun nag_is_five_minutes_after_a_fire() = assertEquals(now + 300_000L, AlertPolicy.nextNagAtMs(now, now + 3_600_000L))
    @Test fun no_nag_once_the_event_starts() = assertEquals(null, AlertPolicy.nextNagAtMs(now, now + 100_000L))
    @Test fun no_nag_after_the_event_started() = assertEquals(null, AlertPolicy.nextNagAtMs(now, now - 1L))

    // same-origin matching
    @Test fun home_always_matches_home() =
        assertTrue(AlertPolicy.sameOrigin("home", null, null, "home", null, null))
    @Test fun home_does_not_match_a_live_location() =
        assertFalse(AlertPolicy.sameOrigin("home", 18.5, 73.8, "last_location", 18.5, 73.8))
    @Test fun nearby_live_locations_match() =
        assertTrue(AlertPolicy.sameOrigin("last_location", 18.5200, 73.8500, "last_location", 18.5210, 73.8510))
    @Test fun far_live_locations_do_not_match() =
        assertFalse(AlertPolicy.sameOrigin("last_location", 18.52, 73.85, "last_location", 18.60, 73.90))
    @Test fun unknown_live_location_counts_as_same_place() =
        assertTrue(AlertPolicy.sameOrigin("last_location", null, null, "last_location", 18.52, 73.85))

    // departure suppression
    @Test fun departure_today_from_same_origin_suppresses() =
        assertTrue(AlertPolicy.departureSuppresses("2026-10-28", "home", 18.52, 73.85, "2026-10-28", "home", 18.52, 73.85))
    @Test fun departure_from_another_day_does_not_suppress() =
        assertFalse(AlertPolicy.departureSuppresses("2026-10-27", "home", 18.52, 73.85, "2026-10-28", "home", 18.52, 73.85))
    @Test fun departure_from_a_different_origin_does_not_suppress() =
        assertFalse(AlertPolicy.departureSuppresses("2026-10-28", "home", 18.52, 73.85, "2026-10-28", "last_location", 18.60, 73.90))

    // "I've left" suppresses later events at the same destination only
    @Test fun departure_same_destination_suppresses() =
        assertTrue(AlertPolicy.departureSuppressesDestination("2026-10-28", 18.52, 73.85, "2026-10-28", 18.5201, 73.8501))
    @Test fun departure_other_destination_does_not_suppress() =
        assertFalse(AlertPolicy.departureSuppressesDestination("2026-10-28", 18.52, 73.85, "2026-10-28", 18.60, 73.90))
    @Test fun departure_previous_day_does_not_suppress() =
        assertFalse(AlertPolicy.departureSuppressesDestination("2026-10-27", 18.52, 73.85, "2026-10-28", 18.52, 73.85))
    @Test fun departure_without_destination_coordinates_does_not_suppress() =
        assertFalse(AlertPolicy.departureSuppressesDestination("2026-10-28", null, null, "2026-10-28", 18.52, 73.85))
    @Test fun event_without_coordinates_is_not_suppressed() =
        assertFalse(AlertPolicy.departureSuppressesDestination("2026-10-28", 18.52, 73.85, "2026-10-28", null, null))

    // early-alarm rearm and delayed delivery
    @Test fun early_alarm_rearms_stored_time() = assertEquals(FireAction.REARM, AlertPolicy.onFire(alert(now + 600_000L), now))
    @Test fun on_time_alarm_notifies() = assertEquals(FireAction.NOTIFY, AlertPolicy.onFire(alert(now), now))
    @Test fun doze_delayed_alarm_still_notifies() = assertEquals(FireAction.NOTIFY, AlertPolicy.onFire(alert(now - 900_000L), now))
    @Test fun started_event_is_skipped() = assertEquals(FireAction.SKIP, AlertPolicy.onFire(alert(now - 900_000L, now - 1L), now))

    // notification Maps action
    @Test fun maps_url_uses_stored_destination() =
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=18.5,73.8&travelmode=driving", AlertPolicy.mapsUrl(18.5, 73.8))
    @Test fun maps_url_is_absent_without_coordinates() {
        assertEquals(null, AlertPolicy.mapsUrl(null, 73.8))
        assertEquals(null, AlertPolicy.mapsUrl(18.5, null))
    }

    private fun alertComputed(computedAt: Long) =
        com.waypoint.app.alerts.StoredAlert("e1", "t", computedAt + 3_600_000L, computedAt + 7_200_000L, computedAt, 10, 20, 0, 0, null, "home")

    @Test fun fresh_traffic_needs_no_refresh() =
        org.junit.Assert.assertFalse(AlertPolicy.staleTraffic(alertComputed(1_000_000L), 1_000_000L + 10 * 60_000L))

    @Test fun stale_traffic_kicks_a_refresh() =
        org.junit.Assert.assertTrue(AlertPolicy.staleTraffic(alertComputed(1_000_000L), 1_000_000L + 118 * 60_000L))
}
