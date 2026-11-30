package ua.olex.tools

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import ua.olex.tools.sensors.ToolSensors

/**
 * The route is one saved string: "" is the home grid, a tool's id opens it, "sensor:<id>" opens a
 * sensor's page. Moving between places is a short fade with the page easing in; Back returns up one level.
 */
@Composable
fun ToolsApp(sensors: ToolSensors, prefs: ToolPrefs) {
    var route by rememberSaveable { mutableStateOf("") }
    val motion = MaterialTheme.motionScheme
    val effects = motion.defaultEffectsSpec<Float>()
    val fastEffects = motion.fastEffectsSpec<Float>()
    val spatial = motion.defaultSpatialSpec<Float>()
    val fastSpatial = motion.fastSpatialSpec<Float>()
    AnimatedContent(route, label = "Tool", transitionSpec = {
        (fadeIn(effects) + scaleIn(spatial, initialScale = 0.96f)) togetherWith (fadeOut(fastEffects) + scaleOut(fastSpatial, targetScale = 0.98f))
    }) { r ->
        val home = { route = "" }
        when {
            r == "" -> HomeScreen { route = it.id }
            r == ToolId.Level.id -> LevelTool(sensors, prefs, home)
            r == ToolId.Angle.id -> AngleTool(sensors, home)
            r == ToolId.Compass.id -> CompassTool(sensors, prefs, home)
            r == ToolId.Light.id -> LightTool(sensors, home)
            r == ToolId.Metal.id -> MetalTool(sensors, prefs, home)
            r == ToolId.Sensors.id -> SensorsTool(sensors, onOpen = { route = "sensor:$it" }, onBack = home)
            r.startsWith("sensor:") -> SensorDetailTool(sensors, r.removePrefix("sensor:"), onBack = { route = ToolId.Sensors.id })
            else -> HomeScreen { route = it.id }
        }
    }
}
