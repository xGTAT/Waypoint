package com.waypoint.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * The root Application class, annotated with @HiltAndroidApp
 * to trigger Hilt's code generation for dependency injection.
 */
@HiltAndroidApp
class WaypointApplication : Application()
