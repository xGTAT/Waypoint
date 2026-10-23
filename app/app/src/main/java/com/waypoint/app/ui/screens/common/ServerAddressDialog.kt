package com.waypoint.app.ui.screens.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.focus.focusProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.waypoint.app.data.ServerAddress
import com.waypoint.app.data.api.WaypointApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ServerAddressViewModel @Inject constructor(val server: ServerAddress, val api: WaypointApi) : ViewModel()

/** Stateless layout, used by the real dialog and by JVM previews. */
@Composable
fun ServerAddressContent(
    address: String, onAddress: (String) -> Unit, status: String?, onTest: () -> Unit, onSave: () -> Unit, onDismiss: () -> Unit,
    /** False only in static previews: with no focus the text cursor never starts blinking, so the render can settle. */
    focusable: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Waypoint server address") },
        text = {
            Column {
                Text("The address of the computer running the Waypoint backend, on the same Wi-Fi as this phone. It changes if your router gives the PC a new address.")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(address, onAddress, modifier = Modifier.focusProperties { canFocus = focusable }, label = { Text("e.g. http://192.168.1.20:8000") }, singleLine = true)
                status?.let { Spacer(Modifier.height(8.dp)); Text(it) }
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text("Save") } },
        dismissButton = { Row2(onTest, onDismiss) },
    )
}

@Composable
private fun Row2(onTest: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.foundation.layout.Row {
        TextButton(onClick = onTest) { Text("Test") }
        TextButton(onClick = onDismiss) { Text("Cancel") }
    }
}

@Composable
fun ServerAddressDialog(onDismiss: () -> Unit, vm: ServerAddressViewModel = hiltViewModel()) {
    var address by remember { mutableStateOf(vm.server.current()) }
    var status by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    ServerAddressContent(
        address, { address = it }, status,
        onTest = {
            val err = vm.server.set(address)
            if (err != null) status = err else scope.launch {
                status = try { vm.api.healthCheck(); "Connected." } catch (e: Exception) { "Could not reach the server at ${vm.server.current()}." }
            }
        },
        onSave = { val err = vm.server.set(address); if (err == null) onDismiss() else status = err },
        onDismiss = onDismiss,
    )
}
