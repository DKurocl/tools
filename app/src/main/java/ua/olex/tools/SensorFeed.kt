package ua.olex.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch

/**
 * A sensor as two states. [raw] follows every event and is only to be read in a draw phase (a Canvas
 * or graphicsLayer lambda), so the tree does not recompose per event; [slow] follows at about 10 Hz
 * and is what text shows. The flow is collected only while the screen is started, so leaving the
 * screen or the app unregisters the sensor.
 */
class SensorFeed<T>(val raw: State<T>, val slow: State<T>, val error: State<Throwable?> = mutableStateOf(null))

@OptIn(FlowPreview::class)
@Composable
fun <T> rememberFeed(flow: Flow<T>, initial: T, sampleMs: Long = 100): SensorFeed<T> {
    val owner = LocalLifecycleOwner.current
    val raw = remember { mutableStateOf(initial) }
    val slow = remember { mutableStateOf(initial) }
    val error = remember { mutableStateOf<Throwable?>(null) }
    LaunchedEffect(flow, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            error.value = null
            // A sensor that cannot be opened is a state the screen can show, not a crash.
            launch { try { flow.collect { raw.value = it } } catch (e: CancellationException) { throw e } catch (e: Exception) { error.value = e } }
            launch { snapshotFlow { raw.value }.sample(sampleMs).collect { slow.value = it } }
        }
    }
    return remember(raw, slow, error) { SensorFeed(raw, slow, error) }
}

/** Three doubles are small enough for activity saved state and do not restart a held sensor reading. */
private val heldVectorSaver = androidx.compose.runtime.saveable.Saver<ua.olex.tools.math.Vec3?, DoubleArray>(
    save = { it?.let { v -> doubleArrayOf(v.x, v.y, v.z) } },
    restore = { ua.olex.tools.math.Vec3(it[0], it[1], it[2]) },
)

@Composable
internal fun rememberHeldVector() = androidx.compose.runtime.saveable.rememberSaveable(stateSaver = heldVectorSaver) {
    mutableStateOf<ua.olex.tools.math.Vec3?>(null)
}
