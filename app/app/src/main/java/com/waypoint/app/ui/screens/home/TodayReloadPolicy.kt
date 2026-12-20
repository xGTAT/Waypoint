package com.waypoint.app.ui.screens.home

import java.time.LocalDate

/** A tab switch alone is not a reason to load again. Edits and day changes are. */
internal fun todayNeedsReload(loadedDay: LocalDate?, today: LocalDate, loadedVersion: Int?, currentVersion: Int): Boolean =
    loadedDay != today || loadedVersion != currentVersion

/**
 * Closing a pop-up is not a reason to load the day again either. Only an edit made inside it
 * changes shared data (which bumps the plan version), and only then is a reload needed.
 */
internal fun sheetCloseNeedsReload(versionAtOpen: Int, currentVersion: Int): Boolean =
    versionAtOpen != currentVersion
