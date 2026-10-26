package com.waypoint.app

import com.waypoint.app.ui.screens.places.IntentKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class IntentKeyTest {
    @Test fun retryOfSameIntentReusesKey() { val k = IntentKey(); assertEquals(k.keyFor("a"), k.keyFor("a")) }
    @Test fun changedIntentGetsNewKey() { val k = IntentKey(); val a = k.keyFor("a"); assertNotEquals(a, k.keyFor("b")) }
    @Test fun afterSuccessSameIntentIsNew() { val k = IntentKey(); val a = k.keyFor("a"); k.clear(); assertNotEquals(a, k.keyFor("a")) }
}
