package com.waypoint.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.ui.design.StrictDismissSheet
import com.waypoint.app.ui.screens.schedule.WeekContent
import com.waypoint.app.ui.screens.schedule.debugWeekEvents
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.time.LocalDate

/**
 * Bulk emulator pass for the event-interactions batch: selection view, swipe-to-delete
 * confirmation, bulk delete confirmation, and the strict sheet swipe-down. Uses the
 * stateless WeekContent with a harness wired exactly like ScheduleScreen.
 */
@org.junit.FixMethodOrder(org.junit.runners.MethodSorters.NAME_ASCENDING)
class EventInteractionsTest {
    @get:Rule val ui = createComposeRule()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun shot(name: String) {
        ui.waitForIdle()
        val f = File(ctx.filesDir, "ei-$name.png")
        val roots = ui.onAllNodes(isRoot()).fetchSemanticsNodes()
        var index = 0
        var best = -1L
        for (i in roots.indices) {
            val area = roots[i].boundsInRoot.width.toLong() * roots[i].boundsInRoot.height.toLong()
            if (area >= best) { best = area; index = i }
        }
        f.outputStream().use { ui.onAllNodes(isRoot())[index].captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Mirrors ScheduleScreen's selection/swipe/dialog wiring around the stateless WeekContent. */
    @Composable
    private fun WeekHarness(swipeLog: MutableList<String>, bulkLog: MutableList<List<String>>) {
        val events = remember { debugWeekEvents("loaded") }
        var selectionMode by remember { mutableStateOf(false) }
        var selectedIds by remember { mutableStateOf(setOf<String>()) }
        var bulkAsk by remember { mutableStateOf(false) }
        var deleteCandidate by remember { mutableStateOf<CalendarEventDto?>(null) }
        fun exitSelection() { selectionMode = false; selectedIds = emptySet(); bulkAsk = false }
        BackHandler(enabled = selectionMode) { exitSelection() }
        com.waypoint.app.ui.theme.WaypointTheme {
            Surface {
                Column {
                    androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                        WeekContent(
                            LocalDate.now(), events, LocalDate.now(), {},
                            onEvent = {}, onSync = {}, syncing = false, calendarProblem = false, onReconnect = {},
                            onEventLongPress = { ev -> selectionMode = true; selectedIds = setOf(ev.id) },
                            selectionMode = selectionMode,
                            selectedIds = selectedIds,
                            onToggleSelect = { ev ->
                                val next = if (ev.id in selectedIds) selectedIds - ev.id else selectedIds + ev.id
                                if (next.isEmpty()) exitSelection() else selectedIds = next
                            },
                            onExitSelection = { exitSelection() },
                            onDeleteSelected = { bulkAsk = true },
                            onSwipeDelete = { ev -> swipeLog += ev.id; deleteCandidate = ev },
                        )
                    }
                }
            }
            deleteCandidate?.let { ev ->
                AlertDialog(
                    onDismissRequest = { deleteCandidate = null },
                    title = { Text(ev.title ?: "(No title)") },
                    text = { Text("Remove this event from Waypoint? The event in Google Calendar is not touched, and syncing later will not bring it back.") },
                    confirmButton = { TextButton(onClick = { deleteCandidate = null }) { Text("Delete") } },
                    dismissButton = { TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") } },
                )
            }
            if (bulkAsk && selectedIds.isNotEmpty()) {
                val n = selectedIds.size
                AlertDialog(
                    onDismissRequest = { bulkAsk = false },
                    title = { Text("Delete $n event" + (if (n == 1) "" else "s") + "?") },
                    text = { Text("They are removed from Waypoint only. Google Calendar is not touched, and syncing later will not bring them back.") },
                    confirmButton = { TextButton(onClick = { bulkLog += selectedIds.toList(); exitSelection() }) { Text("Delete") } },
                    dismissButton = { TextButton(onClick = { bulkAsk = false }) { Text("Cancel") } },
                )
            }
        }
    }

    @Test
    fun t01longPressEntersSelectionView() {
        val swipes = mutableListOf<String>(); val bulks = mutableListOf<List<String>>()
        ui.setContent { WeekHarness(swipes, bulks) }
        ui.onNodeWithText("Next 14 days").assertIsDisplayed()
        ui.onNodeWithText("[WP-TEST] Week event 1").performTouchInput { longClick() }
        ui.onNodeWithText("1 selected").assertIsDisplayed()
        ui.onNodeWithContentDescription("Stop selecting").assertIsDisplayed()
        ui.onNodeWithContentDescription("Delete selected").assertIsDisplayed()
        // Tap toggles further events in and out.
        ui.onNodeWithText("[WP-TEST] Week event 3").performClick()
        ui.onNodeWithText("2 selected").assertIsDisplayed()
        ui.onNodeWithText("[WP-TEST] Week event 3").performClick()
        ui.onNodeWithText("1 selected").assertIsDisplayed()
        shot("selection-view")
    }

    @Test
    fun t02backExitsSelection() {
        val swipes = mutableListOf<String>(); val bulks = mutableListOf<List<String>>()
        ui.setContent { WeekHarness(swipes, bulks) }
        ui.onNodeWithText("[WP-TEST] Week event 1").performTouchInput { longClick() }
        ui.onNodeWithText("1 selected").assertIsDisplayed()
        androidx.test.uiautomator.UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        ui.onNodeWithText("1 selected").assertDoesNotExist()
        ui.onNodeWithText("Next 14 days").assertIsDisplayed()
    }

    @Test
    fun t03swipeRightAsksAndNeverDeletesAlone() {
        val swipes = mutableListOf<String>(); val bulks = mutableListOf<List<String>>()
        ui.setContent { WeekHarness(swipes, bulks) }
        // A partial swipe only reveals the background and never triggers anything.
        ui.onNodeWithText("[WP-TEST] Week event 2").performTouchInput {
            swipe(center, center + Offset(width * 0.25f, 0f), durationMillis = 300)
        }
        assertTrue(swipes.isEmpty())
        // A full swipe past the threshold asks; the row is still there.
        ui.onNodeWithText("[WP-TEST] Week event 2").performTouchInput { swipeRight(durationMillis = 300) }
        ui.waitUntil(timeoutMillis = 5000) { swipes.size == 1 }
        ui.onNodeWithText("Remove this event from Waypoint? The event in Google Calendar is not touched, and syncing later will not bring it back.").assertIsDisplayed()
        shot("swipe-confirm")
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("[WP-TEST] Week event 2").assertIsDisplayed()
    }

    @Test
    fun t04bulkDeleteConfirmsAll() {
        val swipes = mutableListOf<String>(); val bulks = mutableListOf<List<String>>()
        ui.setContent { WeekHarness(swipes, bulks) }
        // WeekContent renders only the selected day, so pick three of today's events.
        ui.onNodeWithText("[WP-TEST] Week event 1").performTouchInput { longClick() }
        ui.onNodeWithText("[WP-TEST] Week event 2").performClick()
        ui.onNodeWithText("[WP-TEST] Week event 3").performClick()
        ui.onNodeWithText("3 selected").assertIsDisplayed()
        ui.onNodeWithContentDescription("Delete selected").performClick()
        ui.onNodeWithText("Delete 3 events?").assertIsDisplayed()
        ui.onNodeWithText("They are removed from Waypoint only. Google Calendar is not touched, and syncing later will not bring them back.").assertIsDisplayed()
        shot("bulk-confirm")
        ui.onNodeWithText("Delete").performClick()
        ui.waitUntil(timeoutMillis = 5000) { bulks.size == 1 }
        assertEquals(listOf("wp-fx-w1", "wp-fx-w2", "wp-fx-w3"), bulks[0].sorted())
        ui.onNodeWithText("Next 14 days").assertIsDisplayed()
    }

    @Test
    fun t05sheetSmallDragTugsBackBigDragDismisses() {
        ui.setContent {
            var o by remember { mutableStateOf(true) }
            com.waypoint.app.ui.theme.WaypointTheme {
                if (o) StrictDismissSheet(
                    onDismiss = { o = false },
                    containerColor = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                ) {
                    Column(Modifier.fillMaxWidth().height(400.dp)) { Text("Sheet body") }
                }
            }
        }
        ui.waitForIdle()
        // Small, slow drag down: the card tugs back and stays.
        ui.onNodeWithText("Sheet body").performTouchInput {
            swipe(center, center + Offset(0f, 60.dp.toPx()), durationMillis = 400)
        }
        ui.waitForIdle()
        ui.onNodeWithText("Sheet body").assertIsDisplayed()
        shot("sheet-tug")
        // Big drag down past a third of the sheet: dismissed.
        ui.onNodeWithText("Sheet body").performTouchInput {
            swipe(center, center + Offset(0f, 300.dp.toPx()), durationMillis = 450)
        }
        ui.waitForIdle()
        ui.onNodeWithText("Sheet body").assertDoesNotExist()
    }

    @Test
    fun t06sheetBackStillDismisses() {
        ui.setContent {
            var o by remember { mutableStateOf(true) }
            com.waypoint.app.ui.theme.WaypointTheme {
                if (o) StrictDismissSheet(
                    onDismiss = { o = false },
                    containerColor = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                ) {
                    Column(Modifier.fillMaxWidth().height(400.dp)) { Text("Sheet body") }
                }
            }
        }
        ui.waitForIdle()
        androidx.test.uiautomator.UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        ui.waitForIdle()
        ui.onNodeWithText("Sheet body").assertDoesNotExist()
    }
}
