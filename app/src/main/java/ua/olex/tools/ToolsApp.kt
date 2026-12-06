package ua.olex.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import ua.olex.family.PageHost

/**
 * The route is one saved string: "" is the home grid, a tool's id opens it, "sensor:<id>" opens a
 * sensor's page. PageHost owns page transitions and predictive Back. Each detail returns to its parent.
 */
@Composable
fun ToolsApp(services: ToolServices, startRoute: String = "") {
    val sensors = services.sensors
    val prefs = services.prefs
    var route by rememberSaveable { mutableStateOf(startRoute) }
    var frameId by rememberSaveable { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val frames = remember(context) { FrozenFrames(context) }
    val clearFrame = { frameId?.let(frames::remove); frameId = null }
    val current = route.ifEmpty { null }
    fun parent(place: String?): String? = when {
        place == "sound:calibration" -> ToolId.Sound.id
        place?.startsWith("sensor:") == true -> ToolId.Sensors.id
        else -> null
    }
    val back = { if (current == ToolId.Magnifier.id) clearFrame(); route = parent(current).orEmpty() }
    PageHost(current, ::parent, { if (it == null) 0 else if (parent(it) == null) 1 else 2 }, back) { shown ->
        val r = shown.orEmpty()
        val home = { route = "" }
        when {
            r == "" -> HomeScreen { route = it.id }
            r == ToolId.Measure.id -> MeasureTool(services, home)
            r == ToolId.Level.id -> LevelTool(sensors, prefs, home)
            r == ToolId.Angle.id -> AngleTool(sensors, home)
            r == ToolId.Compass.id -> CompassTool(sensors, prefs, home)
            r == ToolId.Light.id -> LightTool(sensors, home)
            r == ToolId.Metal.id -> MetalTool(sensors, prefs, home)
            // During predictive Back the previous page is visible before it is active.
            // Keep the microphone closed on the calibration page until navigation commits.
            r == ToolId.Sound.id && current != r -> SoundScreen(SoundState.Empty, prefs.soundOffset, {}, {}, home)
            r == ToolId.Sound.id -> SoundTool(services, onCalibrate = { route = "sound:calibration" }, onBack = home)
            r == "sound:calibration" -> {
                var offset by remember { mutableIntStateOf(prefs.soundOffset) }
                SoundCalibrationScreen(offset, { offset = it; prefs.soundOffset = it }, onBack = { route = ToolId.Sound.id })
            }
            r == ToolId.Torch.id -> TorchTool(services, home)
            r == ToolId.Magnifier.id -> MagnifierTool(services, current == r, frames, frameId, { frameId = it }, clearFrame, back)
            r == ToolId.Sensors.id -> SensorsTool(sensors, onOpen = { route = "sensor:$it" }, onBack = home)
            r.startsWith("sensor:") -> SensorDetailTool(sensors, r.removePrefix("sensor:"), onBack = { route = ToolId.Sensors.id })
            else -> HomeScreen { route = it.id }
        }
    }
}
