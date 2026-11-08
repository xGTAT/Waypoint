package com.waypoint.app.ui.screens.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Server route is not registered and the DB function is not applied. Keep false until both are verified. */
object SavedDataDeleteCapability {
    const val AVAILABLE: Boolean = false
    const val CONFIRM_PHRASE: String = "DELETE SAVED DATA"
    fun canConfirm(typed: String): Boolean = typed.trim() == CONFIRM_PHRASE
}

@Composable
fun DeleteSavedDataDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete saved data") },
        text = {
            androidx.compose.foundation.layout.Column {
                Text("This removes your saved places and category settings. Your calendar is not changed. This cannot be undone.")
                OutlinedTextField(value = typed, onValueChange = { typed = it }, label = { Text("Type DELETE SAVED DATA") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(typed) }, enabled = SavedDataDeleteCapability.canConfirm(typed)) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
