package com.waypoint.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.navigation.compose.composable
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clip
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
    @org.junit.Before fun tz() { androidx.test.espresso.IdlingPolicies.setMasterPolicyTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Kolkata")) }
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
        RouteSummaryDto(label = "Usual route", distanceM = 9800, travelMinutes = 31, freeFlowMinutes = 25, trafficDelayMinutes = 6, congested = true), RouteSummaryDto(label = "Via Baner Road", distanceM = 11000, travelMinutes = 24, freeFlowMinutes = 23, trafficDelayMinutes = 1, congested = false),
        "m", at(8, 30),
    )

    private fun shot(name: String, dark: Boolean, dialog: Boolean = false, freezeClock: Boolean = false, advanceMs: Long = 0, content: @androidx.compose.runtime.Composable () -> Unit) {
        val file = name.replace(".png", if (dark) "_dark.png" else "_light.png")
        // CI log (run 3): AppNotIdleException. The server field autofocuses and its cursor blinks forever, so the
        // Compose idling check never settles. Stop the test clock BEFORE composing, then step it by hand.
        if (freezeClock) rule.mainClock.autoAdvance = false
        try {
            rule.setContent { WaypointTheme(darkTheme = dark) { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) { Surface { content() } } } }
            if (freezeClock) repeat(5) { rule.mainClock.advanceTimeByFrame() }
            if (advanceMs > 0) { rule.mainClock.advanceTimeBy(advanceMs); rule.mainClock.advanceTimeByFrame() }
            if (dialog) rule.onNode(isDialog()).captureRoboImage(out + file) else rule.onRoot().captureRoboImage(out + file)
        } catch (t: Throwable) {
            // Keep the evidence: CI logs only show the exception class, so publish its message and stack with the PNGs.
            File(out).mkdirs()
            File(out + file.replace(".png", "_FAILED.txt")).writeText(t.toString() + "\n" + t.stackTraceToString().take(6000))
            throw t
        }
    }


    private val today0 = nowZ.toLocalDate()
    private fun mon(h: Int, m: Int) = nowZ.plusDays(3).withHour(h).withMinute(m).toInstant().toString()
    private val w1 = CalendarEventDto("w1", "OOP lecture", mon(9, 0), mon(10, 0), "College", 18.46, 73.85, placeId = "p1")
    private val w2 = CalendarEventDto("w2", "Client call", mon(11, 0), mon(11, 30), "Online · no travel", 0.0, 0.0, placeId = "p9")
    private val w3 = CalendarEventDto("w3", "Dentist", mon(14, 0), mon(15, 0))
    private val weekEvents = listOf(w1, w2, w3, e1, e2, e3)

    @Composable private fun today() = com.waypoint.app.ui.screens.home.TodayContent(
        today0, LeavePlanState.Live(plan), listOf(e1, e2, e3), {}, {}, {}, {}, now = nowZ,
    )
    @Composable private fun week() = com.waypoint.app.ui.screens.schedule.WeekContent(
        today0, weekEvents, today0.plusDays(3), {}, {}, {}, false, null, {},
    )
    @Composable private fun unavailable() { Column(Modifier.padding(12.dp)) { LeaveBanner(LeavePlanState.Unavailable("Data Structures lecture", "Live traffic is unavailable right now."), {}, {}) } }
    /** The quick sheet over the Week screen, drawn as the app draws it (scrim, rounded sheet, drag handle). */
    @Composable private fun sheet(plan: DispatchPlanDto?, error: String?) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            week()
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
            Surface(
                Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = androidx.compose.material3.MaterialTheme.colorScheme.background,
            ) {
                Column {
                    androidx.compose.foundation.layout.Box(Modifier.padding(top = 10.dp, bottom = 14.dp).align(androidx.compose.ui.Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                        .background(androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant))
                    com.waypoint.app.ui.design.EventSheetContent(w3, listOf(college, gym), 15, emptyList(), { _, _, _, _ -> }, {})
                }
            }
        }
    }
    @Composable private fun places() = PlacesBody(
        PlacesState(profile = ProfileDto("Home", "Aundh, Pune", 18.56, 73.80, 15), places = listOf(college, gym)),
        notifOk = false, exactOk = true, locationOk = false, onAskNotif = {}, onAskExact = {}, onAskLocation = {},
        onBufferChosen = {}, onDelete = {}, onChangeHome = {}, onAddPlace = {}, serverCard = {},
    )

    @Composable private fun placesLoading() = PlacesBody(
        PlacesState(),
        notifOk = false, exactOk = true, locationOk = false, onAskNotif = {}, onAskExact = {}, onAskLocation = {},
        onBufferChosen = {}, onDelete = {}, onChangeHome = {}, onAddPlace = {}, serverCard = {},
    )
    @Composable private fun weekLoading() = com.waypoint.app.ui.screens.schedule.WeekContent(
        today0, emptyList(), today0, {}, {}, {}, false, null, {}, loading = true,
    )
    @Test fun week_skeleton_light() = shot("26_week_skeleton.png", false, freezeClock = true, advanceMs = 500) { shell("schedule") { weekLoading() } }
    @Test fun week_skeleton_dark() = shot("26_week_skeleton.png", true, freezeClock = true, advanceMs = 500) { shell("schedule") { weekLoading() } }
    @Test fun places_loading_light() = shot("21_places_loading.png", false, freezeClock = true) { shell("places") { placesLoading() } }
    @Test fun places_loading_dark() = shot("21_places_loading.png", true, freezeClock = true) { shell("places") { placesLoading() } }
    @Test fun places_skeleton_light() = shot("22_places_skeleton.png", false, freezeClock = true, advanceMs = 500) { shell("places") { placesLoading() } }
    @Test fun places_skeleton_dark() = shot("22_places_skeleton.png", true, freezeClock = true, advanceMs = 500) { shell("places") { placesLoading() } }
    @Test fun settings_loading_light() = shot("23_settings_loading.png", false, freezeClock = true, advanceMs = 500) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(top = 120.dp)) { com.waypoint.app.ui.screens.settings.CategoriesLoading() } }
    @Test fun home_skeleton_light() = shot("24_home_skeleton.png", false, freezeClock = true, advanceMs = 500) { com.waypoint.app.ui.screens.home.components.HomeSkeleton() }
    @Test fun home_skeleton_dark() = shot("24_home_skeleton.png", true, freezeClock = true, advanceMs = 500) { com.waypoint.app.ui.screens.home.components.HomeSkeleton() }
    @Test fun home_skeleton_shell_light() = shot("25_home_skeleton_shell.png", false, freezeClock = true, advanceMs = 500) { shell("home") { com.waypoint.app.ui.screens.home.components.HomeSkeleton() } }
    @Test fun home_skeleton_shell_dark() = shot("25_home_skeleton_shell.png", true, freezeClock = true, advanceMs = 500) { shell("home") { com.waypoint.app.ui.screens.home.components.HomeSkeleton() } }
    @Test fun settings_loading_dark() = shot("23_settings_loading.png", true, freezeClock = true, advanceMs = 500) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(top = 120.dp)) { com.waypoint.app.ui.screens.settings.CategoriesLoading() } }

    @Test fun today_light() = shot("1_today.png", false) { shell("home") { today() } }
    @Test fun today_dark() = shot("1_today.png", true) { shell("home") { today() } }
    @Test fun week_light() = shot("2_week.png", false) { shell("schedule") { week() } }
    @Test fun week_dark() = shot("2_week.png", true) { shell("schedule") { week() } }
    @Test fun unavailable_light() = shot("3_traffic_unavailable.png", false) { unavailable() }
    @Test fun unavailable_dark() = shot("3_traffic_unavailable.png", true) { unavailable() }
    @Test fun sheet_light() = shot("4_event_quick_sheet.png", false) { sheet(null, null) }
    @Test fun sheet_dark() = shot("4_event_quick_sheet.png", true) { sheet(null, null) }
    @Test fun setup_light() = shot("6_places_and_alerts.png", false) { shell("places") { places() } }
    @Test fun setup_dark() = shot("6_places_and_alerts.png", true) { shell("places") { places() } }
    @Test fun server_dialog_light() = shot("7_server_address_dialog.png", false) { serverDialog() }
    @Test fun server_dialog_dark() = shot("7_server_address_dialog.png", true) { serverDialog() }
    /** Layout-only render of the dialog body on a card. The AlertDialog window itself loops under Robolectric when it holds a text field (see CI diag), so it is verified on a device only. */
    @Composable private fun serverDialog() = androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp), tonalElevation = 6.dp) {
            Column(Modifier.padding(24.dp)) {
                androidx.compose.material3.Text("Waypoint server address", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 16.dp))
                com.waypoint.app.ui.screens.common.ServerAddressBody("http://192.168.1.20:8000", {}, "Could not reach the server at http://192.168.1.20:8000.")
            }
        }
    }
    @Composable private fun shell(route: String, body: @Composable () -> Unit = { today() }) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { body() }
            com.waypoint.app.ui.navigation.WaypointBottomBar(route) {}
        }
    }
    // Sync / retry control (Today error state and Today header).
    @Composable private fun syncError(syncing: Boolean, onRetry: () -> Unit = {}, onSync: () -> Unit = {}, msg: String = com.waypoint.app.data.FailureText.from(java.net.ConnectException("x")).message, onReconnect: (() -> Unit)? = null) =
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            com.waypoint.app.ui.screens.home.SyncErrorBody(msg, syncing, onRetry, onSync, onReconnect)
        }
    @Test fun reconnect_error_light() = shot("19_today_error_reconnect.png", false) { shell("home") { syncError(false, msg = "The server can't read your saved Google connection (its encryption key changed). Reconnect Google: sign out, then sign in again.", onReconnect = {}) } }
    @Test fun reconnect_error_dark() = shot("19_today_error_reconnect.png", true) { shell("home") { syncError(false, msg = "The server can't read your saved Google connection (its encryption key changed). Reconnect Google: sign out, then sign in again.", onReconnect = {}) } }
    @Test fun reconnect_button_fires() {
        var n = 0
        rule.setContent { WaypointTheme(darkTheme = false) { Surface { syncError(false, onReconnect = { n++ }) } } }
        rule.onNodeWithText("Reconnect Google").assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals(1, n)
    }
    @Test fun no_reconnect_button_for_network_error() {
        rule.setContent { WaypointTheme(darkTheme = false) { Surface { syncError(false) } } }
        org.junit.Assert.assertTrue(rule.onAllNodesWithText("Reconnect Google").fetchSemanticsNodes().isEmpty())
    }
    @Test fun sync_error_light() = shot("17_today_error_retry.png", false) { shell("home") { syncError(false) } }
    @Test fun sync_error_dark() = shot("17_today_error_retry.png", true) { shell("home") { syncError(false) } }
    @Test fun sync_error_syncing_light() = shot("18_today_error_syncing.png", false, freezeClock = true) { shell("home") { syncError(true) } }
    /** Network error offers only Retry (no Sync calendar). The reconnect flow offers all three. */
    @Test fun sync_error_network_shows_only_retry() {
    var retry = 0; var sync = 0
    rule.setContent { WaypointTheme(darkTheme = false) { Surface { syncError(false, { retry++ }, { sync++ }) } } }
    rule.onNodeWithText("Retry").assertIsDisplayed().performClick()
    org.junit.Assert.assertEquals(1, retry); org.junit.Assert.assertEquals(0, sync)
    org.junit.Assert.assertTrue(rule.onAllNodesWithText("Sync calendar").fetchSemanticsNodes().isEmpty())
}
/** Reconnect flow: Retry, Sync calendar and Reconnect Google each fire exactly their own callback once. */
@Test fun sync_error_reconnect_flow_buttons_behave() {
    var retry = 0; var sync = 0; var rec = 0
    rule.setContent { WaypointTheme(darkTheme = false) { Surface { syncError(false, { retry++ }, { sync++ }, onReconnect = { rec++ }) } } }
    rule.onNodeWithText("Retry").assertIsDisplayed().performClick()
    rule.onNodeWithText("Sync calendar").assertIsDisplayed().performClick()
    rule.onNodeWithText("Reconnect Google").assertIsDisplayed().performClick()
    org.junit.Assert.assertEquals(1, retry); org.junit.Assert.assertEquals(1, sync); org.junit.Assert.assertEquals(1, rec)
}
    /** While a sync runs the buttons are disabled and the Sync label is replaced by a spinner. Rendered directly in the syncing state (the clock is frozen because the spinner animates forever). */
    @Test fun sync_error_buttons_disabled_while_syncing() {
        rule.mainClock.autoAdvance = false
        rule.setContent { WaypointTheme(darkTheme = false) { Surface { syncError(true, onReconnect = {}) } } }
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithText("Retry").assertIsNotEnabled()
        rule.onNodeWithText("Reconnect Google").assertIsNotEnabled()
        org.junit.Assert.assertTrue(rule.onAllNodesWithText("Sync calendar").fetchSemanticsNodes().isEmpty())
    }
    /** Today header: the sync icon is present and calls back. */
    @Test fun today_header_sync_icon() {
        var sync = 0
        rule.setContent { WaypointTheme(darkTheme = false) { Surface {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) { com.waypoint.app.ui.screens.home.TodayContent(today0, LeavePlanState.Live(plan), listOf(e1), {}, {}, {}, {}, now = nowZ, onSync = { sync++ })
        } } } }
        rule.onNodeWithContentDescription("Sync calendar").assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals(1, sync)
    }
    /** Dark Today with event cards: the sheet and the raised rows must be two different blacks. */
    @Test fun today_dark_surfaces() = shot("30_today_dark_surfaces.png", true) { shell("home") { todayWithCards() } }

    @Composable private fun todayWithCards() {
        // Times relative to the real clock, because Today drops events that have already ended.
        val t = java.time.OffsetDateTime.now()
        val a = CalendarEventDto("s1", "Design review", t.plusHours(1).toString(), t.plusHours(2).toString(), "Office", 18.5300, 73.8900)
        val b = CalendarEventDto("s2", "Call with Sam", t.plusHours(3).toString(), t.plusHours(4).toString(), "Home", 18.5200, 73.8500)
        com.waypoint.app.ui.screens.home.TodayContent(
            java.time.LocalDate.now(), LeavePlanState.Live(plan), listOf(a, b), {}, {}, {}, {},
            now = java.time.ZonedDateTime.now(),
        )
    }

    @Test fun shell_light() = shot("9_app_shell_today_with_nav.png", false) { shell("home") }
    @Test fun shell_dark() = shot("9_app_shell_today_with_nav.png", true) { shell("home") }
    @Test fun splash_light() = shot("10_splash_final_frame.png", false) { com.waypoint.app.ui.screens.splash.SplashContent(List(8) { 1f }) }
    @Test fun splash_dark() = shot("10_splash_final_frame.png", true) { com.waypoint.app.ui.screens.splash.SplashContent(List(8) { 1f }) }
    /** Sampled motion: the event row's enter animation at fixed test-clock times (row index 2, so a 90 ms stagger delay). */
    @Test fun motion_frames() {
        rule.mainClock.autoAdvance = false
        rule.setContent { WaypointTheme(darkTheme = false) { Surface { Column { com.waypoint.app.ui.design.EventRow(e1, {}, 2) } } } }
        var t = 0L
        for (target in listOf(16L, 100L, 200L, 400L)) {
            rule.mainClock.advanceTimeBy(target - t); t = target
            rule.onRoot().captureRoboImage(out + "11_motion_row_t%03dms.png".format(target))
        }
    }
    private fun frames(prefix: String, times: List<Long>, dark: Boolean = false, act: () -> Unit = {}) {
        var t = 0L
        for (target in times) {
            rule.mainClock.advanceTimeBy(target - t); t = target
            rule.onRoot().captureRoboImage(out + "%s_t%04dms.png".format(prefix, target))
        }
    }
    /** Startup: the real SplashScreen composable on the test clock. */
    @Test fun motion_splash() {
        rule.mainClock.autoAdvance = false
        rule.setContent { WaypointTheme(darkTheme = false) { com.waypoint.app.ui.screens.splash.SplashScreen(true, {}, {}) } }
        frames("13_motion_splash", listOf(16L, 200L, 400L, 800L))
    }
    /** Small screen plus 1.3x font: with everything expanded, the Save button must still be reachable by scrolling. */
    @Test fun sheet_save_reachable_on_small_screen_large_font() {
        rule.setContent {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 1.3f),
            ) {
                WaypointTheme(darkTheme = false) {
                    Surface { androidx.compose.foundation.layout.Box(Modifier.size(width = 360.dp, height = 420.dp)) {
                        com.waypoint.app.ui.design.EventSheetContent(w3, listOf(college, gym), 15, emptyList(), { _, _, _, _ -> }, {})
                    } }
                }
            }
        }
        rule.onNodeWithText("Choose a place").performClick()
        rule.onNodeWithText("Save").performScrollTo().assertIsDisplayed()
        File(out).mkdirs()
        rule.onRoot().captureRoboImage(out + "17_sheet_small_screen_save_reached.png")
        File(out + "17_sheet_small_screen_save_reachable.txt").writeText("PASS: Save reachable at 360x420 dp, font 1.3x, place list expanded\n")
    }
    /** Quick sheet: expanding "Choose a place" at test-clock times. */
    @Test fun motion_sheet_expand() {
        rule.mainClock.autoAdvance = false
        rule.setContent { WaypointTheme(darkTheme = false) { Surface { com.waypoint.app.ui.design.EventSheetContent(w3, listOf(college, gym), 15, emptyList(), { _, _, _, _ -> }, {}) } } }
        rule.mainClock.advanceTimeBy(50)
        rule.onNodeWithText("Choose a place").performClick()
        frames("14_motion_sheet", listOf(16L, 90L, 180L, 400L))
    }
    /** Tab change: a real NavHost using the app's transition specs (dummy screens). */
    @Test fun motion_tab_transition() {
        rule.mainClock.autoAdvance = false
        lateinit var nav: androidx.navigation.NavHostController
        rule.setContent {
            nav = androidx.navigation.compose.rememberNavController()
            WaypointTheme(darkTheme = false) { Surface {
                androidx.navigation.compose.NavHost(nav, "a",
                    enterTransition = { com.waypoint.app.ui.design.wpEnter(false) }, exitTransition = { com.waypoint.app.ui.design.wpExit(false) }) {
                    composable("a") { androidx.compose.material3.Text("Screen A", style = androidx.compose.material3.MaterialTheme.typography.displaySmall) }
                    composable("b") { androidx.compose.material3.Text("Screen B", style = androidx.compose.material3.MaterialTheme.typography.displaySmall) }
                }
            } }
        }
        rule.mainClock.advanceTimeBy(100)
        rule.runOnUiThread { nav.navigate("b") }
        frames("15_motion_tab", listOf(16L, 90L, 180L, 400L))
    }
    /** Reduced motion: with the system animator scale at 0 the row must be fully visible on the first frame. */
    @Test fun motion_reduced() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        android.provider.Settings.Global.putFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        rule.mainClock.autoAdvance = false
        rule.setContent { WaypointTheme(darkTheme = false) { Surface { Column { com.waypoint.app.ui.design.EventRow(e1, {}, 2) } } } }
        frames("16_motion_reduced", listOf(16L, 100L))
    }
    @Test fun notification_text() {
        val a = { age: Long -> StoredAlert("1", "Data Structures lecture", 0, 0, now.toEpochMilli() - age * 60_000, 15, 31, 6, 7, "Via Baner Road", "home") }
        File(out).mkdirs()
        File(out + "8_notification_text.txt").writeText(
            "Title: Time to leave for Data Structures lecture\n\nFRESH (checked 3 min ago):\n" + Notifier.body(a(3), now.toEpochMilli()) +
                "\n\nSTALE (refresh failed, checked 40 min ago):\n" + Notifier.body(a(40), now.toEpochMilli()) + "\n",
        )
    }
}
