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
        installCrashLog()
        com.waypoint.app.alerts.AlertScheduler.recoverIfInterrupted(this)
        com.waypoint.app.alerts.Notifier.ensureChannel(this)
        com.waypoint.app.alerts.RefreshWorker.schedulePeriodic(this)
    }

    /** Last-resort crash record: writes the fatal stack to filesDir/last_crash.txt (pullable via adb), then chains to the previous handler. */
    private fun installCrashLog() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                getFileStreamPath("last_crash.txt").writeText(
                    "time=" + java.time.Instant.now() + " thread=" + t.name + "\n" + android.util.Log.getStackTraceString(e))
            }
            prev?.uncaughtException(t, e) ?: kotlin.system.exitProcess(1)
        }
    }
}
