package com.waypoint.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Back from a non-Today tab must return to the tab he was on before, not always to Today.
 * These run [selectTab] - the same function the bottom bar calls - against a stand-in for the
 * nav controller: popTo(route) truncates the stack to that entry and reports whether it was
 * there, push(route) appends.
 */
class TabBackStackTest {

    private val home = Screen.Home.route
    private val week = Screen.Schedule.route
    private val places = Screen.Places.route

    private class FakeHost(var stack: List<String>) : TabHost {
        override fun popTo(route: String): Boolean {
            val at = stack.indexOf(route)
            if (at < 0) return false
            stack = stack.subList(0, at + 1).toList()
            return true
        }
        override fun push(route: String) { stack = stack + route }
    }

    private fun tap(stack: List<String>, target: String): List<String> {
        val host = FakeHost(stack)
        selectTab(host, target)
        return host.stack
    }

    private fun back(stack: List<String>): List<String> =
        if (stack.size <= 1) stack else stack.dropLast(1)

    @Test
    fun today_then_week_leaves_today_underneath_so_back_returns_to_today() {
        val stack = tap(listOf(home), week)
        assertEquals(listOf(home, week), stack)
        assertEquals(listOf(home), back(stack))
    }

    @Test
    fun today_then_places_then_week_back_walks_week_to_places_to_today() {
        var stack = tap(listOf(home), places)
        stack = tap(stack, week)
        assertEquals(listOf(home, places, week), stack)
        stack = back(stack)
        assertEquals(listOf(home, places), stack)   // the tab he was on before, not Today
        assertEquals(listOf(home), back(stack))
    }

    @Test
    fun tapping_the_tab_he_is_on_changes_nothing() {
        assertEquals(listOf(home, week), tap(listOf(home, week), week))
    }

    @Test
    fun tapping_today_from_a_tab_returns_to_today_without_duplicating_it() {
        assertEquals(listOf(home), tap(listOf(home, places, week), home))
    }

    @Test
    fun switching_back_to_a_tab_already_underneath_returns_to_it_instead_of_stacking_it_again() {
        assertEquals(listOf(home, week), tap(listOf(home, week, places), week))
    }

    @Test
    fun back_from_today_is_the_platforms_own() {
        // Only Today is left, so there is no tab underneath for back to land on: the system
        // handles it (leave the app). Nothing here invents a destination for it.
        val stack = back(tap(listOf(home), week))
        assertEquals(listOf(home), stack)
        assertEquals(listOf(home), back(stack))
    }

    @Test
    fun the_stack_never_holds_the_same_tab_twice() {
        var stack = listOf(home)
        for (target in listOf(week, places, week, places, home, week, home, places)) {
            stack = tap(stack, target)
            assertEquals("duplicate tab in $stack", stack.distinct(), stack)
            assertEquals(home, stack.first())
        }
    }
}
