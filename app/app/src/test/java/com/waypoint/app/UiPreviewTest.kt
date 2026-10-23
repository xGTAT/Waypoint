package com.waypoint.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.waypoint.app.data.model.CalendarEventDto
import com.waypoint.app.data.model.DispatchPlanDto
import com.waypoint.app.data.model.RouteSummaryDto
import com.waypoint.app.ui.screens.home.LeaveBanner
import com.waypoint.app.ui.screens.home.LeavePlanState
import com.waypoint.app.ui.screens.schedule.EventRow
import com.waypoint.app.ui.theme.WaypointTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Static previews rendered on the JVM (Robolectric), not a run on a device. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h900dp-xxhdpi")
class UiPreviewTest {
    @get:Rule val rule = createComposeRule()

    private fun plan(delay: Int, alt: Boolean): DispatchPlanDto {
        val now = Instant.now()
        return DispatchPlanDto(
            "e1", "DBMS lecture", now.plus(70, ChronoUnit.MINUTES).toString(), "home", 10, "category",
            now.plus(25, ChronoUnit.MINUTES).toString(), "upcoming",
            RouteSummaryDto("Usual route", 9800, 29 + delay, 22, delay, delay >= 3),
            if (alt) RouteSummaryDto("Via Baner Road", 11000, 24, 22, 2, false) else null,
            "m", now.toString(),
        )
    }

    @Test fun states() {
        val start = Instant.now().plus(1, ChronoUnit.HOURS).toString()
        rule.setContent {
            WaypointTheme {
                Surface {
                    Column(Modifier.padding(12.dp)) {
                        LeaveBanner(LeavePlanState.Live(plan(12, true)), {}, {}, Modifier.padding(4.dp))
                        LeaveBanner(LeavePlanState.Unavailable("DBMS lecture", "Live traffic is unavailable right now."), {}, {}, Modifier.padding(4.dp))
                        LeaveBanner(LeavePlanState.NeedsLocation("Physics lab"), {}, {}, Modifier.padding(4.dp))
                        EventRow(CalendarEventDto("1", "DBMS lecture", start, start, "College", 18.5, 73.8, bufferOverrideMinutes = 25), {})
                        EventRow(CalendarEventDto("2", "Physics lab", start, start), {})
                    }
                }
            }
        }
        rule.onRoot().captureRoboImage("/tmp/wp_preview/states.png")
    }
}
