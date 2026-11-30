package ua.olex.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import ua.olex.family.FamilyGroup
import ua.olex.family.FamilyRow
import ua.olex.family.PageScaffold
import ua.olex.tools.math.LuxReference
import ua.olex.tools.math.LuxStats
import ua.olex.tools.sensors.ToolSensors

data class LuxSnapshot(val current: Double, val average: Double, val max: Double) {
    companion object { val Empty = LuxSnapshot(Double.NaN, Double.NaN, Double.NaN) }
}

@Composable
fun LightTool(sensors: ToolSensors, onBack: () -> Unit) {
    if (!sensors.hasLight) { MissingSensor("Light", "light", onBack); return }
    val stats = remember { LuxStats() }
    var generation by remember { mutableIntStateOf(0) }
    val flow = remember(sensors, generation) { sensors.lux().onStart { stats.reset() }.map { stats.add(it); LuxSnapshot(stats.current, stats.average, stats.max) } }
    val feed = rememberFeed(flow, LuxSnapshot.Empty)
    LightScreen(feed.slow.value, onReset = { generation++ }, onBack = onBack)
}

@Composable
fun LightScreen(snapshot: LuxSnapshot, onReset: () -> Unit, onBack: () -> Unit) {
    PageScaffold("Light", onBack) {
        val ref = if (snapshot.current.isNaN()) null else LuxReference.nearestBelow(snapshot.current)
        BigReading(Format.lux(snapshot.current), when {
            snapshot.current.isNaN() -> "Waiting for the sensor"
            ref == null -> "Darker than moonlight"
            else -> "About as bright as: ${ref.first.lowercase()} (${Format.lux(ref.second)} and up)"
        })
        FamilyGroup(null, listOf(
            { place -> FamilyRow(place, "Average", Format.lux(snapshot.average)) },
            { place -> FamilyRow(place, "Peak", Format.lux(snapshot.max)) },
        ))
        Column(Modifier.fillMaxWidth()) { ToolButton("Reset", onReset, Modifier.fillMaxWidth()) }
        AccuracyNote("Phone light sensors are rough, often 20% or more off, and sit near the front camera. Cover it to measure darkness.")
    }
}
