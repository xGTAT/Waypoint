package com.waypoint.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Back from a non-Today tab must return to the tab he was on before, not always to Today.
 * These tests run [tabAction] against a stand-in for the nav controller's back stack: a pop
 * to a route leaves that route on top, a push appends, and back removes the top entry.
 */
class TabBackStackTest {

    private val home = Screen.Home.route
    private val week = Screen.Schedule.route
    private val places = Screen.Places.route

    private fun tap(stack: List<String>, target: String): List<String> =
        when (val action = tabAction(stack, target, home)) {
            TabAction.None -> stack
            TabAction.BackToToday -> listOf(home)
            is TabAction.BackTo -> stack.subList(0, stack.indexOf(action.route) + 1).toList()
            is TabAction.Open -> stack + action.route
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
        stack = back(stack)
        assertEquals(listOf(home), stack)
    }

    @Test
    fun tapping_the_tab_he_is_on_changes_nothing() {
        assertEquals(TabAction.None, tabAction(listOf(home, week), week, home))
        assertEquals(listOf(home, week), tap(listOf(home, week), week))
    }

    @Test
    fun tapping_today_from_a_tab_returns_to_today_without_duplicating_it() {
        assertEquals(TabAction.BackToToday, tabAction(listOf(home, places, week), home, home))
        assertEquals(listOf(home), tap(listOf(home, places, week), home))
    }

    @Test
    fun switching_back_to_a_tab_already_underneath_returns_to_it_instead_of_stacking_it_again() {
        assertEquals(TabAction.BackTo(week), tabAction(listOf(home, week, places), week, home))
        assertEquals(listOf(home, week), tap(listOf(home, week, places), week))
    }

    @Test
    fun back_from_today_is_the_platforms_own() {
        // Only Today is left, so there is no tab underneath for back to land on: the system
        // handles it (leave the app). Nothing in tabAction invents a destination for it.
        val stack = tap(listOf(home), week).let { back(it) }
        assertEquals(listOf(home), stack)
        assertEquals(listOf(home), back(stack))
    }

    @Test
    fun the_stack_never_holds_two_of_the_same_tab_in_a_row() {
        var stack = listOf(home)
        for (target in listOf(week, places, week, places, home, week, home, places)) {
            stack = tap(stack, target)
            assertEquals("duplicate tab in $stack", stack.distinct(), stack)
            assertEquals(home, stack.first())
        }
    }
}
