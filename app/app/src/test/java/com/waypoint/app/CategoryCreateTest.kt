package com.waypoint.app

import com.waypoint.app.ui.screens.places.IntentKey
import com.waypoint.app.ui.screens.settings.SubmitGuard
import com.waypoint.app.ui.screens.settings.closeAfterCreate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryCreateTest {
    @Test fun secondTapWhileRunningIsRefused() { val g = SubmitGuard(); assertTrue(g.tryStart()); assertFalse(g.tryStart()) }
    @Test fun canSubmitAgainAfterFinish() { val g = SubmitGuard(); g.tryStart(); g.finish(); assertTrue(g.tryStart()) }
    @Test fun retryOfSameCategoryReusesKey() { val k = IntentKey(); assertEquals(k.keyFor("Gym|10"), k.keyFor("Gym|10")) }
    @Test fun differentBufferGetsNewKey() { val k = IntentKey(); val a = k.keyFor("Gym|10"); assertNotEquals(a, k.keyFor("Gym|15")) }
    @Test fun keyIsNewAfterSuccess() { val k = IntentKey(); val a = k.keyFor("Gym|10"); k.clear(); assertNotEquals(a, k.keyFor("Gym|10")) }
    @Test fun dialogClosesOnlyOnSuccess() { assertTrue(closeAfterCreate(true, false, true)) }
    @Test fun dialogStaysOpenOnFailure() { assertFalse(closeAfterCreate(true, false, false)) }
    @Test fun dialogStaysOpenWhileRunning() { assertFalse(closeAfterCreate(true, true, true)) }
}
