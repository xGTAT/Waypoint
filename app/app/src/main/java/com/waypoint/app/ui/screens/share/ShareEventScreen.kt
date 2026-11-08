package com.waypoint.app.ui.screens.share

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.waypoint.app.share.EventTextParser
import com.waypoint.app.ui.design.WpType
import com.waypoint.app.ui.screens.schedule.ScheduleViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Confirm screen for text shared into Waypoint (Share -> Waypoint). The parser's
 * guess is pre-filled; the user edits anything and taps Add. Creates a manual event
 * in Waypoint only - nothing is written to Google Calendar.
 */
@Composable
fun ShareEventScreen(
    sharedText: String,
    onDone: () -> Unit,
    vm: ScheduleViewModel = hiltViewModel(),
) {
    val st by vm.state.collectAsState()
    val parsed = remember(sharedText) { EventTextParser.parse(sharedText) }
    var title by remember { mutableStateOf(parsed.title) }
    var dayText by remember { mutableStateOf(parsed.day.toString()) }
    var startText by remember { mutableStateOf(parsed.startMin?.let { "%02d:%02d".format(it / 60, it % 60) } ?: "09:00") }
    var endText by remember { mutableStateOf(parsed.endMin?.let { "%02d:%02d".format(it / 60, it % 60) } ?: "10:00") }
    var chosenPlace by remember {
        mutableStateOf(parsed.placeText?.let { wanted ->
            st.places.firstOrNull { it.name.equals(wanted, ignoreCase = true) }?.id
        })
    }
    var placeMenu by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(st.message, st.error) { (st.message ?: st.error)?.let { snack.showSnackbar(it); vm.clearMessage(); if (st.message != null) onDone() } }

    fun parseMin(s: String): Int? = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(s.trim())?.let {
        val h = it.groupValues[1].toInt(); val m = it.groupValues[2].toInt()
        if (h in 0..23 && m in 0..59) h * 60 + m else null
    }
    val day = try { LocalDate.parse(dayText.trim()) } catch (_: Exception) { null }
    val startMin = parseMin(startText); val endMin = parseMin(endText)
    val valid = title.isNotBlank() && day != null && startMin != null && endMin != null && endMin > startMin

    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text("SHARED EVENT", style = WpType.kicker, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Add to Waypoint", style = WpType.title)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = dayText, onValueChange = { dayText = it }, label = { Text("Day (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Row {
                OutlinedTextField(value = startText, onValueChange = { startText = it }, label = { Text("Start") }, singleLine = true, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(value = endText, onValueChange = { endText = it }, label = { Text("End") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Box {
                OutlinedButton(onClick = { placeMenu = true }) {
                    Text(st.places.firstOrNull { it.id == chosenPlace }?.name ?: "No place")
                }
                DropdownMenu(expanded = placeMenu, onDismissRequest = { placeMenu = false }) {
                    DropdownMenuItem(text = { Text("No place") }, onClick = { chosenPlace = null; placeMenu = false })
                    st.places.forEach { p ->
                        DropdownMenuItem(text = { Text(p.name) }, onClick = { chosenPlace = p.id; placeMenu = false })
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { vm.createEvent(day!!, title.trim(), startMin!!, endMin!!, chosenPlace) },
                enabled = valid && !st.loading,
            ) { Text("Add event") }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
}
