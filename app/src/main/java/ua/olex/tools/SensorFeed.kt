package ua.olex.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import ua.olex.tools.sensors.ToolSensors

/**
 * A sensor as two states. [raw] follows every event and is only to be read in a draw phase (a Canvas
 * or graphicsLayer lambda), so the tree does not recompose per event; [slow] follows at about 10 Hz
 * and is what text shows. The flow is collected only while the screen is started, so leaving the
 * screen or the app unregisters the sensor.
 */
class SensorFeed<T>(val raw: State<T>, val slow: State<T>)

@OptIn(FlowPreview::class)
@Composable
fun <T> rememberFeed(flow: Flow<T>, initial: T, sampleMs: Long = 100): SensorFeed<T> {
    val owner = LocalLifecycleOwner.current
    val raw = remember { mutableStateOf(initial) }
    val slow = remember { mutableStateOf(initial) }
    LaunchedEffect(flow, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { flow.collect { raw.value = it } }
            launch { snapshotFlow { raw.value }.sample(sampleMs).collect { slow.value = it } }
        }
    }
    return remember(raw, slow) { SensorFeed(raw, slow) }
}

/** The sensors of this phone, created once per activity. */
@Composable
fun rememberToolSensors(): ToolSensors {
    val context = LocalContext.current
    return remember(context) { ToolSensors(context.getSystemService(android.hardware.SensorManager::class.java)) }
}
