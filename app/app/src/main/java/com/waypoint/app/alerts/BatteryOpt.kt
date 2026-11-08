package com.waypoint.app.alerts

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Battery-optimization access keeps leave alerts alive: an "optimized" app can be
 * force-stopped by the system, which cancels every alarm until the user reopens it.
 * Play allows this direct request for alarm-core apps. Asked once ever.
 */
object BatteryOpt {
    private const val FILE = "battery_opt"
    private const val ASKED = "asked_once"

    fun isIgnoring(c: Context): Boolean =
        (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)

    fun asked(c: Context): Boolean = c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(ASKED, false)

    fun markAsked(c: Context) { c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(ASKED, true).apply() }

    fun requestIntent(c: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}"))

    fun settingsIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}

/** One-time prompt after sign-in when the app is still battery-optimized. */
@Composable
fun BatteryPromptEffect() {
    val ctx = LocalContext.current
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!BatteryOpt.isIgnoring(ctx) && !BatteryOpt.asked(ctx)) show = true }
    if (show) {
        AlertDialog(
            onDismissRequest = { BatteryOpt.markAsked(ctx); show = false },
            title = { Text("Keep leave alerts reliable") },
            text = { Text("Android can stop Waypoint in the background and silence your leave alerts. Allow \"Don't optimize\" battery usage?") },
            confirmButton = {
                TextButton(onClick = { BatteryOpt.markAsked(ctx); show = false; ctx.startActivity(BatteryOpt.requestIntent(ctx)) }) { Text("Allow") }
            },
            dismissButton = { TextButton(onClick = { BatteryOpt.markAsked(ctx); show = false }) { Text("Not now") } },
        )
    }
}

/** One note per day when a stored leave alert never fired: the app was stopped. */
@Composable
fun MissedAlertEffect() {
    val ctx = LocalContext.current
    var missed by remember { mutableStateOf<List<StoredAlert>>(emptyList()) }
    LaunchedEffect(Unit) {
        val m = MissedAlertCheck.missed(ctx, System.currentTimeMillis())
        if (m.isNotEmpty()) {
            m.forEach { AlertScheduler.cancel(ctx, it.eventId) }   // stale: re-armed by the refresh worker if still needed
            if (!MissedAlertCheck.shownToday(ctx)) missed = m
        }
    }
    if (missed.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { MissedAlertCheck.markShown(ctx); missed = emptyList() },
            title = { Text("You may have missed a leave alert") },
            text = { Text("Android stopped Waypoint before your alert could fire. Letting Waypoint ignore battery optimization keeps alerts reliable.") },
            confirmButton = {
                TextButton(onClick = { MissedAlertCheck.markShown(ctx); missed = emptyList(); ctx.startActivity(BatteryOpt.settingsIntent()) }) { Text("Battery settings") }
            },
            dismissButton = { TextButton(onClick = { MissedAlertCheck.markShown(ctx); missed = emptyList() }) { Text("Dismiss") } },
        )
    }
}

object MissedAlertCheck {
    private const val FILE = "missed_alert_note"
    private const val LAST_DAY = "last_day"
    private const val GRACE_MS = 10 * 60_000L

    /** A stored alert counts as missed when its leave time passed and it never fired. */
    fun isMissed(a: StoredAlert, nowMs: Long): Boolean = a.firedAtMs == null && nowMs >= a.leaveAtMs + GRACE_MS

    fun missed(c: Context, nowMs: Long): List<StoredAlert> =
        LeaveAlertStore.ids(c).mapNotNull { LeaveAlertStore.get(c, it) }.filter { isMissed(it, nowMs) }

    fun shownToday(c: Context): Boolean =
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(LAST_DAY, null) == java.time.LocalDate.now().toString()

    fun markShown(c: Context) {
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(LAST_DAY, java.time.LocalDate.now().toString()).apply()
    }
}
