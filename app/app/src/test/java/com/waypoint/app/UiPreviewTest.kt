package com.waypoint.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.waypoint.app.alerts.Notifier
import com.waypoint.app.alerts.StoredAlert
import com.waypoint.app.data.model.*
import com.waypoint.app.ui.screens.common.ServerAddressContent
import com.waypoint.app.ui.screens.home.LeaveBanner
import com.waypoint.app.ui.screens.home.LeavePlanState
import com.waypoint.app.ui.screens.places.PlacesBody
import com.waypoint.app.ui.screens.places.PlacesState
import com.waypoint.app.ui.screens.schedule.EventDialog
import com.waypoint.app.ui.screens.schedule.EventRow
import com.waypoint.app.ui.theme.WaypointTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Static previews rendered on the JVM (Robolectric + Roborazzi). NOT a run on a device.
 * One fixture: the user's general early-arrival is 15 min; "DBMS lecture" has its own 25 min override.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h900dp-xxhdpi")
class UiPreviewTest {
    @get:Rule val rule = createComposeRule()
    private val out = "/tmp/wp_preview/"
    private val now = Instant.now()
    private val start = now.plus(80, ChronoUnit.MINUTES).toString()

    private val college = PlaceDto("p1", "College", "VIT, Bibwewadi, Pune", 18.46, 73.85)
    private val gym = PlaceDto("p2", "Gym", "Kothrud, Pune", 18.50, 73.81)
    private val dbms = CalendarEventDto("1", "DBMS lecture", start, start, "College", 18.46, 73.85, placeId = "p1", bufferOverrideMinutes = 25)
    private val lab = CalendarEventDto("2", "Physics lab", start, start)
    private val plan = DispatchPlanDto(
        "1", "DBMS lecture", start, "home", 25, "event", now.plus(14, ChronoUnit.MINUTES).toString(), "upcoming",
        RouteSummaryDto("Usual route", 9800, 41, 29, 12, true), RouteSummaryDto("Via Baner Road", 11000, 33, 30, 3, false),
        "m", now.toString(),
    )

    private fun shot(name: String, dialog: Boolean = false, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { WaypointTheme { content() } }
        if (dialog) rule.onNode(isDialog()).captureRoboImage(out + name) else rule.onRoot().captureRoboImage(out + name)
    }

    @Test fun home_and_schedule_rows() = shot("1_home_banner_and_rows.png") {
        Surface { Column(Modifier.padding(12.dp)) {
            LeaveBanner(LeavePlanState.Live(plan), {}, {}, Modifier.padding(4.dp))
            EventRow(dbms, {}); EventRow(lab, {})
        } }
    }
    @Test fun home_unavailable() = shot("2_home_unavailable.png") {
        Surface { Column(Modifier.padding(12.dp)) { LeaveBanner(LeavePlanState.Unavailable("DBMS lecture", "Live traffic is unavailable right now."), {}, {}) } }
    }
    @Test fun event_dialog_bulk_and_buffer() = shot("3_event_dialog_bulk_assign_and_buffer.png", dialog = true) {
        EventDialog(lab, listOf(college, gym), null, "Live traffic is unavailable right now, so there is no leave time to show.", false,
            { _, _ -> }, { _, _, _ -> }, { _, _ -> }, {}, {})
    }
    @Test fun event_dialog_with_plan() = shot("4_event_dialog_with_live_plan.png", dialog = true) {
        EventDialog(dbms, listOf(college, gym), plan, null, false, { _, _ -> }, { _, _, _ -> }, { _, _ -> }, {}, {})
    }
    @Test fun places() = shot("5_places_and_alerts.png") {
        PlacesBody(
            PlacesState(profile = ProfileDto("Home", "Aundh, Pune", 18.56, 73.80, 15), places = listOf(college, gym)),
            notifOk = false, exactOk = false, onBack = {}, onAskNotif = {}, onAskExact = {}, onAskLocation = {},
            onBufferChosen = {}, onDelete = {}, onChangeHome = {}, onAddPlace = {}, serverCard = {},
        )
    }
    @Test fun server_dialog() = shot("6_server_address_dialog.png", dialog = true) {
        ServerAddressContent("http://192.168.1.20:8000", {}, "Could not reach the server at http://192.168.1.20:8000.", {}, {}, {})
    }
    @Test fun notification_text() {
        val a = { age: Long -> StoredAlert("1", "DBMS lecture", 0, 0, now.toEpochMilli() - age * 60_000, 25, 41, 12, 8, "Via Baner Road", "home") }
        File(out).mkdirs()
        File(out + "7_notification_text.txt").writeText(
            "Title: Time to leave for DBMS lecture\n\nFRESH (checked 3 min ago):\n" + Notifier.body(a(3), now.toEpochMilli()) +
                "\n\nSTALE (refresh failed, checked 40 min ago):\n" + Notifier.body(a(40), now.toEpochMilli()) + "\n",
        )
    }
}
