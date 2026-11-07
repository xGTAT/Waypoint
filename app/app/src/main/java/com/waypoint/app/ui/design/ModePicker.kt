package com.waypoint.app.ui.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.waypoint.app.data.model.DispatchPlanDto

val travelModes = listOf("car", "bicycle", "pedestrian", "metro")
fun modeName(value:String?):String = when(value) { "car" -> "Car"; "bicycle" -> "Bicycle"; "pedestrian" -> "Walking"; "metro" -> "Metro"; else -> "Preferred mode" }
fun estimateSpan(p:DispatchPlanDto):String {
    val low=p.travelLowMinutes.takeIf { it>0 } ?: p.usual.travelMinutes
    val high=p.travelHighMinutes.takeIf { it>=low } ?: low
    return if (low==high) "$low min" else "$low-$high min"
}

/** A native menu, not a badge row. Keeps the app's existing type and Material color roles. */
@Composable
fun ModePicker(value:String?, label:String, enabled:Boolean=true, allowDefault:Boolean=false, onChange:(String?)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical=12.dp)) {
        Text(label,style=MaterialTheme.typography.titleMedium)
        Box {
            TextButton(onClick={expanded=true},enabled=enabled,modifier=Modifier.heightIn(min=48.dp)) { Text(modeName(value)) }
            DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                if(allowDefault) DropdownMenuItem(text={Text("Use preferred mode")},onClick={expanded=false;onChange(null)})
                travelModes.forEach { mode -> DropdownMenuItem(text={Text(modeName(mode))},onClick={expanded=false;onChange(mode)}) }
            }
        }
        if(value=="metro") Text("Pune only. Scheduled, no live delays.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
