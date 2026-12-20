package com.waypoint.app.ui.navigation

/** What a bottom-tab tap must do to the nav back stack. */
internal sealed interface TabAction {
    /** That tab is already the current screen. */
    data object None : TabAction

    /** Back to the Today entry, dropping the tabs opened above it. */
    data object BackToToday : TabAction

    /** The tapped tab is already on the stack: return to that entry instead of duplicating it. */
    data class BackTo(val route: String) : TabAction

    /** Push the tab on top of the current one, so back returns to the tab he came from. */
    data class Open(val route: String) : TabAction
}

/**
 * The tabs share one back stack (the app has no per-tab stacks), and back walks that stack.
 *
 * So a tab tap pushes the new tab on top of the current one instead of replacing it: Today →
 * Week leaves Today underneath, and back from Week is Today. From Week, Places leaves both
 * underneath, and back walks Places → Week → Today. Today is the root: going back to it drops
 * the tabs opened above it, and back from Today is the platform's own (leave the app).
 *
 * A tab already on the stack is returned to rather than pushed again, so switching back and
 * forth cannot grow the stack or make back repeat a tab.
 */
internal fun tabAction(stack: List<String>, target: String, home: String): TabAction = when {
    stack.lastOrNull() == target -> TabAction.None
    target == home -> TabAction.BackToToday
    target in stack -> TabAction.BackTo(target)
    else -> TabAction.Open(target)
}
