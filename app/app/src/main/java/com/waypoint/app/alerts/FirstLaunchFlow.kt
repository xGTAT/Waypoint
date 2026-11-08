package com.waypoint.app.alerts

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.waypoint.app.ui.design.WaypointMark

/** Device-local, one-time flow. Decisions are saved before launching an OS permission dialog. */
internal fun firstLaunchStage(saved: String?, batteryAsked: Boolean, batteryGranted: Boolean, notificationsGranted: Boolean): String =
    when {
        saved == "done" -> "done"
        saved == "notifications" || saved == "battery_wait" -> if (notificationsGranted) "done" else "notifications"
        batteryAsked || batteryGranted -> if (notificationsGranted) "done" else "notifications"
        else -> "battery"
    }

@Composable
fun FirstLaunchPermissionFlow() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("first_launch_flow", android.content.Context.MODE_PRIVATE) }
    var stage by remember {
        mutableStateOf(firstLaunchStage(prefs.getString("stage", null), BatteryOpt.asked(ctx), BatteryOpt.isIgnoring(ctx), Notifier.canNotify(ctx)))
    }
    LaunchedEffect(Unit) { prefs.edit().putString("stage", stage).commit() }
    fun move(next: String) { prefs.edit().putString("stage", next).commit(); stage = next }
    fun afterBattery() { move(if (Notifier.canNotify(ctx)) "done" else "notifications") }
    val batteryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { afterBattery() }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { move("done") }

    if (stage == "done") { MissedAlertEffect(); return }
    if (stage == "battery_wait") return // OS permission dialog is foregrounded. No overlapping notification ask.
    val battery = stage == "battery"
    Dialog(
        onDismissRequest = { if (battery) { BatteryOpt.markAsked(ctx); afterBattery() } else move("done") },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(background = Color.Black)) {
                    WaypointMark(Modifier.size(44.dp))
                }
                Spacer(Modifier.height(96.dp))
                Icon(if (battery) Icons.Outlined.BatteryChargingFull else Icons.Outlined.Notifications,
                    contentDescription = null, tint = Color(0xFFF2F2F2), modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(32.dp))
                Text(if (battery) "Keep alerts running?" else "Turn on notifications?",
                    color = Color(0xFFF2F2F2), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                Text(if (battery) "Let Waypoint run in the background so your leave alerts can arrive on time."
                    else "Get a heads-up to get ready and an alert when it's time to leave.",
                    color = Color(0xFFA6A6A6), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(72.dp))
                Button(
                    onClick = {
                        if (battery) {
                            BatteryOpt.markAsked(ctx)
                            move("battery_wait")
                            try { batteryLauncher.launch(BatteryOpt.requestIntent(ctx)) }
                            catch (_: android.content.ActivityNotFoundException) { afterBattery() }
                        } else {
                            move("done") // A denial or process restart must not trigger an automatic repeat.
                            if (Build.VERSION.SDK_INT >= 33 && !Notifier.canNotify(ctx)) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    modifier = Modifier.widthIn(max = 270.dp).fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF8A5C), contentColor = Color(0xFF3A1200)),
                ) { Text(if (battery) "Yes" else "Turn on notifications", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { if (battery) { BatteryOpt.markAsked(ctx); afterBattery() } else move("done") },
                    modifier = Modifier.heightIn(min = 48.dp)) { Text("Not now", color = Color(0xFFF2F2F2), fontWeight = FontWeight.Bold) }
            }
        }
    }
}
