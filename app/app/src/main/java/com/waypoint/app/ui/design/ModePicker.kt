package com.waypoint.app.ui.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.waypoint.app.data.model.DispatchPlanDto
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Car
import com.composables.icons.lucide.Bike
import com.composables.icons.lucide.Footprints
import com.composables.icons.lucide.TrainFront
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.SlidersHorizontal

val travelModes = listOf("car", "bicycle", "pedestrian", "metro")
fun modeName(value:String?):String = when(value) { "car" -> "Car"; "bicycle" -> "Bike"; "pedestrian" -> "Walking"; "metro" -> "Metro"; else -> "Preferred mode" }
fun estimateSpan(p:DispatchPlanDto):String {
    val low=p.travelLowMinutes.takeIf { it>0 } ?: p.usual.travelMinutes
    val high=p.travelHighMinutes.takeIf { it>=low } ?: low
    return if (low==high) "$low min" else "$low-$high min"
}

/** Icon + label buttons with native selected/disabled semantics and visible surfaces. */
@Composable
fun ModePicker(value:String?, label:String, enabled:Boolean=true, allowDefault:Boolean=false,
    metroAvailable:Boolean=false, onChange:(String?)->Unit) {
    val choices = if (allowDefault) listOf<String?>(null) + travelModes else travelModes
    Column(Modifier.fillMaxWidth().padding(vertical=12.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(label,style=MaterialTheme.typography.titleMedium)
        choices.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                pair.forEach { mode ->
                    val available = modeSelectable(mode, metroAvailable)
                    val selected = value == mode
                    val icon = when(mode) { "car" -> Lucide.Car; "bicycle" -> Lucide.Bike; "pedestrian" -> Lucide.Footprints; "metro" -> Lucide.TrainFront; else -> Lucide.SlidersHorizontal }
                    FilterChip(selected=selected, onClick={onChange(mode)}, enabled=enabled && available,
                        modifier=Modifier.weight(1f).heightIn(min=48.dp), shape=RoundedCornerShape(12.dp),
                        leadingIcon={Icon(icon,null,Modifier.size(20.dp))},
                        trailingIcon=if(selected) ({Icon(Lucide.Check,"Selected",Modifier.size(16.dp))}) else null,
                        label={Text(if(mode==null) "Preferred mode" else modeName(mode), fontWeight=FontWeight.SemiBold)},
                        border=FilterChipDefaults.filterChipBorder(enabled=enabled && available,selected=selected))
                }
                if(pair.size==1) Spacer(Modifier.weight(1f))
            }
        }
        Text(if(metroAvailable) "Bike isn't available. Metro uses scheduled times, not live delays." else "Bike isn't available. Metro needs a supported route and service time.",
            style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun modeSelectable(mode: String?, metroAvailable: Boolean) = mode != "bicycle" && (mode != "metro" || metroAvailable)
