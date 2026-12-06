package ua.olex.tools

import android.hardware.Sensor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.util.Locale
import ua.olex.family.EntryIcon
import ua.olex.family.FamilyGroup
import ua.olex.family.FamilyRow
import ua.olex.family.Glyph
import ua.olex.family.PageScaffold
import ua.olex.tools.sensors.Reading
import ua.olex.tools.sensors.SensorInfo
import ua.olex.tools.sensors.ToolSensors

/** One sensor in the list; [id] is stable across runs so a page can be restored. */
data class SensorItem(val id: String, val name: String, val summary: String)

data class SensorDetail(val title: String, val facts: List<Pair<String, String>>, val valueLabels: List<String>, val unit: String)

internal fun SensorInfo.id() = "${sensor.type}|${sensor.name}"

internal fun SensorInfo.item() = SensorItem(id(), name, "${typeName.replaceFirstChar { it.uppercase() }}, $vendor")

internal fun unitOf(type: Int) = when (type) {
    Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GRAVITY, Sensor.TYPE_LINEAR_ACCELERATION -> "m/s²"
    Sensor.TYPE_GYROSCOPE -> "rad/s"
    Sensor.TYPE_MAGNETIC_FIELD -> "µT"
    Sensor.TYPE_LIGHT -> "lx"
    Sensor.TYPE_PRESSURE -> "hPa"
    Sensor.TYPE_PROXIMITY -> "cm"
    Sensor.TYPE_AMBIENT_TEMPERATURE -> "°C"
    Sensor.TYPE_RELATIVE_HUMIDITY -> "%"
    else -> ""
}

internal fun SensorInfo.detail(): SensorDetail {
    fun n(v: Float) = String.format(Locale.US, "%.4g", v)
    val u = unitOf(sensor.type)
    val delay = when {
        minDelayUs > 0 -> String.format(Locale.US, "%.1f ms", minDelayUs / 1000.0)
        minDelayUs == 0 -> "On change"
        else -> "One shot"
    }
    return SensorDetail(
        name,
        listOf(
            "Type" to typeName.replaceFirstChar { it.uppercase() }, "Vendor" to vendor.ifBlank { "Unknown" },
            "Range" to "${n(range)} $u".trim(), "Resolution" to "${n(resolution)} $u".trim(),
            "Power" to "${n(powerMilliAmp)} mA", "Fastest rate" to delay, "Wakes the phone" to if (wakeUp) "Yes" else "No",
        ),
        when (valueCount) { 1 -> listOf("Value"); 4 -> listOf("x", "y", "z", "w"); else -> listOf("x", "y", "z") }, u,
    )
}

/** Every sensor of the phone. Nothing is registered here: only the sensor whose page is open is. */
@Composable
fun SensorsTool(sensors: ToolSensors, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val items = remember(sensors) { sensors.catalog().map { it.item() } }
    SensorsScreen(items, onOpen, onBack)
}

@Composable
fun SensorsScreen(items: List<SensorItem>, onOpen: (String) -> Unit, onBack: () -> Unit) {
    PageScaffold("Sensors", onBack) {
        if (items.isEmpty()) ua.olex.family.EmptyState(Glyph.SENSORS, "No sensors found", "This phone did not report any sensor.")
        else FamilyGroup(null, items.map { item -> { place -> FamilyRow(place, item.name, item.summary, leading = { EntryIcon(Glyph.SENSORS) }, onClick = { onOpen(item.id) }) } })
    }
}

@Composable
fun SensorDetailTool(sensors: ToolSensors, id: String, onBack: () -> Unit) {
    val info = remember(sensors, id) { sensors.catalog().firstOrNull { it.id() == id } }
    if (info == null) {
        PageScaffold("Sensor", onBack) { ua.olex.family.EmptyState(Glyph.SENSORS, "Sensor not found", "It is no longer reported by this phone.") }
        return
    }
    val detail = remember(info) { info.detail() }
    val feed = rememberFeed(remember(info) { sensors.readings(info.sensor) }, null as Reading?)
    SensorDetailScreen(detail, feed.slow.value?.values?.toList(), onBack)
}

@Composable
fun SensorDetailScreen(detail: SensorDetail, values: List<Float>?, onBack: () -> Unit) {
    PageScaffold("Sensor readings", onBack) {
        FamilyGroup(detail.title, detail.valueLabels.mapIndexed { i, label ->
            { place -> FamilyRow(place, label, values?.getOrNull(i)?.let { String.format(Locale.US, "%.3f %s", it, detail.unit).trim() } ?: "Waiting for the sensor") }
        })
        FamilyGroup("About this sensor", detail.facts.map { (k, v) -> { place -> FamilyRow(place, k, v) } })
    }
}
