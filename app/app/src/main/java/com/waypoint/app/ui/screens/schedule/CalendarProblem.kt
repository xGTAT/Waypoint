package com.waypoint.app.ui.screens.schedule

/** The one action that can fix a refused calendar sync. */
enum class CalendarProblemAction {
    /** The user has to sign in again and share the calendar. */
    Reconnect,

    /** Nothing to fix: the sync can simply be tried again. */
    Wait,

    /** Our own problem (the stored token cannot be read); nothing the user does helps. */
    OurSide,
}

/** What the Week screen says when a sync is refused, and the one action that helps. */
data class CalendarProblem(
    val title: String,
    val message: String,
    val action: CalendarProblemAction,
)

/**
 * Map the server's refusal code to the one thing the person can do about it. The codes stay on
 * the server and in its logs; the screen only ever shows one of three human situations, because
 * that is the only part that changes what the user should do.
 */
internal fun calendarProblem(code: String?): CalendarProblem = when (code) {
    "not_connected", "access_denied", "access_revoked" -> CalendarProblem(
        title = "Google Calendar isn't connected",
        message = "Reconnect Google and tick the Calendar permission so Waypoint can read your events.",
        action = CalendarProblemAction.Reconnect,
    )
    "token_unreadable" -> CalendarProblem(
        title = "Calendar sync is blocked on our side",
        message = "This is a problem on our side, not on your phone, so reconnecting won't help. We're fixing it.",
        action = CalendarProblemAction.OurSide,
    )
    else -> CalendarProblem(
        title = "Couldn't reach Google Calendar",
        message = "Nothing to fix. Try again in a moment.",
        action = CalendarProblemAction.Wait,
    )
}
