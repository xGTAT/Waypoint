package com.waypoint.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.test.platform.app.InstrumentationRegistry
import com.waypoint.app.ui.design.ModePicker
import com.waypoint.app.ui.design.MetroAvailability
import com.waypoint.app.ui.screens.places.SearchDialog
import com.waypoint.app.ui.screens.places.Target
import com.waypoint.app.data.SavedReadCache
import com.waypoint.app.data.model.PlaceDto
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import java.io.File

class RequestedChangesTest {
    @get:Rule val ui=createComposeRule()
    private val ctx get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun shot(name:String) {
        ui.waitForIdle()
        val f=File(ctx.filesDir,"bulk-$name.png")
        f.outputStream().use { ui.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
    }
    @Test fun settingsModesHaveSelectedAndDisabledButtons() {
        ui.setContent { var mode by remember { mutableStateOf<String?>("car") }; com.waypoint.app.ui.theme.WaypointTheme { ModePicker(mode,"Preferred mode",metroAvailable=false) { mode=it } } }
        ui.onNodeWithText("Car").assertIsSelected()
        ui.onNodeWithText("Bike").assertIsNotEnabled()
        ui.onNodeWithText("Metro").assertIsNotEnabled()
        ui.onNodeWithText("Walking").performClick().assertIsSelected()
        shot("settings-light")
    }
    @Test fun eventModesIncludePreferredAndSupportedMetro() {
        ui.setContent { var mode by remember { mutableStateOf<String?>(null) }; com.waypoint.app.ui.theme.WaypointTheme(darkTheme=true) { ModePicker(mode,"Getting there by",allowDefault=true,metroAvailable=true) { mode=it } } }
        ui.onNodeWithText("Preferred mode").assertIsSelected()
        ui.onNodeWithText("Metro").assertIsEnabled().performClick().assertIsSelected()
        ui.onNodeWithText("Bike").assertIsNotEnabled()
        shot("event-dark")
    }
    @Test fun freshPlaceDialogOffersNativeLocationAction() {
        ui.setContent { com.waypoint.app.ui.theme.WaypointTheme { SearchDialog(Target.PLACE,emptyList(),false,false,null,{}, {}, { _,_-> }) } }
        ui.onNodeWithText("Use current location").assertIsEnabled()
        ui.onNodeWithText("Name (e.g. College)").assertExists()
        shot("place-dialog")
    }
    @Test fun locationTapOpensAndroidPermissionPrompt() {
        ui.setContent { com.waypoint.app.ui.theme.WaypointTheme { SearchDialog(Target.PLACE,emptyList(),false,false,null,{}, {}, { _,_-> }) } }
        ui.onNodeWithText("Use current location").performClick()
        val device=androidx.test.uiautomator.UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        assertTrue("Expected native Android permission prompt",device.wait(androidx.test.uiautomator.Until.hasObject(androidx.test.uiautomator.By.pkg("com.android.permissioncontroller")),5000))
        device.pressBack()
    }
    @Test fun recreatedCacheKeepsPlacesAndSeparatesAccounts() {
        var account:String?="bulk-one"
        val c=SavedReadCache(ctx) { account };c.clear()
        val places=listOf(PlaceDto("bulk-test","Test saved place",null,18.5,73.8))
        c.write("places",SavedReadCache.PLACES,places)
        assertEquals(places,SavedReadCache(ctx) { account }.read<List<PlaceDto>>("places",SavedReadCache.PLACES))
        account="bulk-two"
        assertNull(c.read<List<PlaceDto>>("places",SavedReadCache.PLACES))
        c.clear()
    }
    @Test fun largeTextModeButtonsStayReadable() {
        ui.setContent { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(2.625f,2f)) {
            com.waypoint.app.ui.theme.WaypointTheme { ModePicker("car","Preferred mode",metroAvailable=false) {} }
        } }
        ui.onNodeWithText("Walking").assertIsDisplayed()
        ui.onNodeWithText("Metro").assertIsDisplayed()
        shot("large-text")
    }
    @Test fun deviceLocationOffOpensNativeLocationSettings() {
        val automation=InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.executeShellCommand("pm grant ${ctx.packageName} android.permission.ACCESS_COARSE_LOCATION").use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() }
        automation.executeShellCommand("cmd location set-location-enabled false").use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() }
        try {
            ui.setContent { com.waypoint.app.ui.theme.WaypointTheme { SearchDialog(Target.PLACE,emptyList(),false,false,null,{}, {}, { _,_-> }) } }
            ui.onNodeWithText("Use current location").performClick()
            val device=androidx.test.uiautomator.UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            assertTrue(device.wait(androidx.test.uiautomator.Until.hasObject(androidx.test.uiautomator.By.pkg("com.android.settings")),5000))
            device.pressBack()
        } finally { automation.executeShellCommand("cmd location set-location-enabled true").close() }
    }
    @Test fun supportedAndUnsupportedMetroCoverage() {
        assertTrue(MetroAvailability.home(ctx,18.50712,73.80525))
        assertFalse(MetroAvailability.home(ctx,28.6,77.2))
        assertTrue(MetroAvailability.event(ctx,18.50712,73.80525,18.55762,73.90895,"2026-11-09T12:00:00+05:30"))
        assertFalse(MetroAvailability.event(ctx,18.50712,73.80525,18.55762,73.90895,"2026-11-09T02:00:00+05:30"))
    }
}
