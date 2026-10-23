package com.waypoint.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
    @org.junit.Before fun tz() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Kolkata")) }
    private val out = "/tmp/wp_preview/"
    // Fixed demo clock: Friday 23 Oct 2026, 8:34 AM IST. Everything below derives from it.
    private val zone = java.time.ZoneId.of("Asia/Kolkata")
    private val nowZ = java.time.ZonedDateTime.of(2026, 10, 23, 8, 34, 0, 0, zone)
    private val now = nowZ.toInstant()
    private fun at(h: Int, m: Int) = nowZ.withHour(h).withMinute(m).toInstant().toString()

    private val college = PlaceDto("p1", "College", "VIT, Bibwewadi, Pune", 18.46, 73.85)
    private val gym = PlaceDto("p2", "Gym", "Kothrud, Pune", 18.50, 73.81)
    // Data Structures 10:00, general early-arrival 15 min, usual drive 31 min => leave 9:14, checked 8:30.
    private val e1 = CalendarEventDto("1", "Data Structures lecture", at(10, 0), at(11, 0), "College", 18.46, 73.85, placeId = "p1")
    private val e2 = CalendarEventDto("2", "Team sync", at(13, 0), at(13, 30))
    private val e3 = CalendarEventDto("3", "DBMS lab", at(16, 30), at(18, 0), "College", 18.46, 73.85, placeId = "p1", bufferOverrideMinutes = 25)
    private val lab = CalendarEventDto("4", "Physics lab", at(10, 0).let { nowZ.plusDays(1).withHour(11).withMinute(0).toInstant().toString() }, nowZ.plusDays(1).withHour(12).toInstant().toString())
    private val plan = DispatchPlanDto(
        "1", "Data Structures lecture", at(10, 0), "home", 15, "general", at(9, 14), "upcoming",
        RouteSummaryDto("Usual route", 9800, 31, 25, 6, true), RouteSummaryDto("Via Baner Road", 11000, 24, 23, 1, false),
        "m", at(8, 30),
    )

    private fun shot(name: String, dark: Boolean, dialog: Boolean = false, freezeClock: Boolean = false, content: @androidx.compose.runtime.Composable () -> Unit) {
        val file = name.replace(".png", if (dark) "_dark.png" else "_light.png")
        rule.setContent { WaypointTheme(darkTheme = dark) { Surface { content() } } }
        // The server field autofocuses and its cursor blinks forever, so the compose idling check never settles.
        // Freezing the test clock after the first frame makes the capture deterministic.
        if (freezeClock) { rule.mainClock.autoAdvance = false; repeat(3) { rule.mainClock.advanceTimeByFrame() } }
        if (dialog) rule.onNode(isDialog()).captureRoboImage(out + file) else rule.onRoot().captureRoboImage(out + file)
    }


    @androidx.compose.runtime.Composable private fun today() { Column(Modifier.padding(12.dp)) {
        androidx.compose.material3.Text("Today", style = androidx.compose.material3.MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(4.dp))
        LeaveBanner(LeavePlanState.Live(plan), {}, {}, Modifier.padding(4.dp), now = nowZ)
        EventRow(e1, {}); EventRow(e2, {}); EventRow(e3, {})
    } }
    @androidx.compose.runtime.Composable private fun week() { Column(Modifier.padding(12.dp)) {
        androidx.compose.material3.Text("Friday, Oct 23", style = androidx.compose.material3.MaterialTheme.typography.titleLarge, modifier = Modifier.padding(4.dp))
        EventRow(e1, {}); EventRow(e2, {}); EventRow(e3, {})
        androidx.compose.material3.Text("Saturday, Oct 24", style = androidx.compose.material3.MaterialTheme.typography.titleLarge, modifier = Modifier.padding(4.dp))
        EventRow(lab, {})
    } }
    @androidx.compose.runtime.Composable private fun unavailable() { Column(Modifier.padding(12.dp)) { LeaveBanner(LeavePlanState.Unavailable("Data Structures lecture", "Live traffic is unavailable right now."), {}, {}) } }
    @androidx.compose.runtime.Composable private fun editorBulk() = EventDialog(e2, listOf(college, gym), null, "Live traffic is unavailable right now, so there is no leave time to show.", false,
        { _, _ -> }, { _, _, _ -> }, { _, _ -> }, {}, {})
    @androidx.compose.runtime.Composable private fun editorPlan() = EventDialog(e1, listOf(college, gym), plan, null, false, { _, _ -> }, { _, _, _ -> }, { _, _ -> }, {}, {})
    @androidx.compose.runtime.Composable private fun places() = PlacesBody(
        PlacesState(profile = ProfileDto("Home", "Aundh, Pune", 18.56, 73.80, 15), places = listOf(college, gym)),
        notifOk = false, exactOk = false, onBack = {}, onAskNotif = {}, onAskExact = {}, onAskLocation = {},
        onBufferChosen = {}, onDelete = {}, onChangeHome = {}, onAddPlace = {}, serverCard = {},
    )

    @Test fun today_light() = shot("1_today.png", false) { today() }
    @Test fun today_dark() = shot("1_today.png", true) { today() }
    @Test fun week_light() = shot("2_week.png", false) { week() }
    @Test fun week_dark() = shot("2_week.png", true) { week() }
    @Test fun unavailable_light() = shot("3_traffic_unavailable.png", false) { unavailable() }
    @Test fun unavailable_dark() = shot("3_traffic_unavailable.png", true) { unavailable() }
    @Test fun editor_bulk_light() = shot("4_editor_bulk_assign_buffer.png", false, true) { editorBulk() }
    @Test fun editor_bulk_dark() = shot("4_editor_bulk_assign_buffer.png", true, true) { editorBulk() }
    @Test fun editor_plan_light() = shot("5_editor_with_live_plan.png", false, true) { editorPlan() }
    @Test fun editor_plan_dark() = shot("5_editor_with_live_plan.png", true, true) { editorPlan() }
    @Test fun places_light() = shot("6_places_and_alerts.png", false) { places() }
    @Test fun places_dark() = shot("6_places_and_alerts.png", true) { places() }
    @Test fun server_dialog_light() = shot("7_server_address_dialog.png", false, dialog = true, freezeClock = true) { serverDialog() }
    @Test fun server_dialog_dark() = shot("7_server_address_dialog.png", true, dialog = true, freezeClock = true) { serverDialog() }
    @Composable private fun serverDialog() = ServerAddressContent("http://192.168.1.20:8000", {}, "Could not reach the server at http://192.168.1.20:8000.", {}, {}, {})
    @Composable private fun shell(route: String) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { today() }
            com.waypoint.app.ui.navigation.WaypointBottomBar(route) {}
        }
    }
    @Test fun shell_light() = shot("9_app_shell_today_with_nav.png", false) { shell("home") }
    @Test fun shell_dark() = shot("9_app_shell_today_with_nav.png", true) { shell("home") }
    @Test fun splash_light() = shot("10_splash_final_frame.png", false) { com.waypoint.app.ui.screens.splash.SplashContent(List(8) { 1f }) }
    @Test fun splash_dark() = shot("10_splash_final_frame.png", true) { com.waypoint.app.ui.screens.splash.SplashContent(List(8) { 1f }) }
    @Test fun notification_text() {
        val a = { age: Long -> StoredAlert("1", "Data Structures lecture", 0, 0, now.toEpochMilli() - age * 60_000, 15, 31, 6, 7, "Via Baner Road", "home") }
        File(out).mkdirs()
        File(out + "8_notification_text.txt").writeText(
            "Title: Time to leave for Data Structures lecture\n\nFRESH (checked 3 min ago):\n" + Notifier.body(a(3), now.toEpochMilli()) +
                "\n\nSTALE (refresh failed, checked 40 min ago):\n" + Notifier.body(a(40), now.toEpochMilli()) + "\n",
        )
    }
}
