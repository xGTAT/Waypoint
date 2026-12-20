package com.waypoint.app.ui.navigation

/**
 * The bottom tabs, as seen by a tab tap: pop back to a destination if it is already on the back
 * stack, otherwise push it.
 *
 * The tabs share one back stack (the app has no per-tab stacks), and back walks that stack. A tab
 * tap therefore returns to the tab if it is already underneath (Today -> Places -> Week leaves
 * [Today, Places, Week], and tapping Week from Places returns to the Places entry rather than
 * stacking a second Week), and otherwise pushes the tab on top so the tab he came from stays
 * underneath and back returns to it. Back from Today is the platform's own: nothing is left under
 * it. Back stays the navigation library's pop, so the pop transition and the predictive-back
 * animation are unchanged.
 */
internal interface TabHost {
    /** Pop back to [route] if it is on the stack. Returns false when it is not, so nothing moved. */
    fun popTo(route: String): Boolean

    /** Push [route] on top of the current tab. */
    fun push(route: String)
}

/** Select a bottom tab: return to it if it is already on the stack, otherwise open it. */
internal fun selectTab(host: TabHost, target: String) {
    if (!host.popTo(target)) host.push(target)
}
