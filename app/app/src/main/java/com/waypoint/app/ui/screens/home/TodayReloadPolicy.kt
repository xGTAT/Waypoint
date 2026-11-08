package com.waypoint.app.ui.screens.home

import java.time.LocalDate

/** A tab switch alone is not a reason to load again. Edits and day changes are. */
internal fun todayNeedsReload(loadedDay: LocalDate?, today: LocalDate, loadedVersion: Int?, currentVersion: Int): Boolean =
    loadedDay != today || loadedVersion != currentVersion
