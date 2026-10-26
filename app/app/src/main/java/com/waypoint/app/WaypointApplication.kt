package com.waypoint.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * The root Application class, annotated with @HiltAndroidApp
 * to trigger Hilt's code generation for dependency injection.
 */
@HiltAndroidApp
class WaypointApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        com.waypoint.app.alerts.AlertScheduler.recoverIfInterrupted(this)
        com.waypoint.app.alerts.Notifier.ensureChannel(this)
        com.waypoint.app.alerts.RefreshWorker.schedulePeriodic(this)
    }
}
