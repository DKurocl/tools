package ua.olex.tools

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.olex.family.PageScaffold
import ua.olex.family.ROW_GAP_DP
import ua.olex.family.RowPlace
import ua.olex.family.SwitchRow
import ua.olex.family.rememberHaptics
import ua.olex.tools.math.MetalDetector
import ua.olex.tools.math.MetalReading
import ua.olex.tools.math.ToneGenerator
import ua.olex.tools.sensors.ToolSensors

/** What the detector knows: still learning the field, or a reading against the learned baseline. */
data class MetalState(val progress: Double, val baseline: Double, val magnitude: Double, val reading: MetalReading?) {
    val ready: Boolean get() = reading != null
    companion object { val Starting = MetalState(0.0, Double.NaN, Double.NaN, null) }
}

@Composable
fun MetalTool(sensors: ToolSensors, prefs: ToolPrefs, onBack: () -> Unit) {
    if (!sensors.hasMagnetic) { MissingSensor("Metal", "magnetic field", onBack); return }
    val detector = remember { MetalDetector() }
    var generation by remember { mutableIntStateOf(0) }
    val flow = remember(sensors, generation) {
        sensors.magneticField().onStart { detector.reset() }.map { s ->
            val r = detector.add(s.field)
            MetalState(detector.progress, detector.baseline, s.field.length, r)
        }
    }
    val feed = rememberFeed(flow, MetalState.Starting)
    var tone by remember { mutableStateOf(prefs.metalTone) }
    var haptics by remember { mutableStateOf(prefs.metalHaptics) }
    MetalFeedback(level = { feed.raw.value.reading?.level ?: 0.0 }, tone = tone, haptics = haptics)
    MetalScreen(
        state = feed.slow.value, level = { feed.raw.value.reading?.level ?: 0.0 }, tone = tone, haptics = haptics,
        onTone = { tone = it; prefs.metalTone = it }, onHaptics = { haptics = it; prefs.metalHaptics = it },
        onRecalibrate = { generation++ }, onBack = onBack,
    )
}

@Composable
fun MetalScreen(state: MetalState, level: () -> Double, tone: Boolean, haptics: Boolean, onTone: (Boolean) -> Unit, onHaptics: (Boolean) -> Unit, onRecalibrate: () -> Unit, onBack: () -> Unit) {
    PageScaffold("Metal", onBack) {
        if (!state.ready) {
            BigReading("Measuring", "Hold the phone still, away from metal, while it learns the field around it.")
            LinearProgressIndicator(progress = { state.progress.toFloat() }, modifier = Modifier.fillMaxWidth())
            MetalControls(tone, haptics, onTone, onHaptics, onRecalibrate)
        } else {
            val r = state.reading!!
            Adaptive(visual = { Gauge(level) }) {
                BigReading(Format.microTesla(r.delta, signed = true), "Field ${Format.microTesla(state.magnitude)}   Baseline ${Format.microTesla(state.baseline)}")
                MetalControls(tone, haptics, onTone, onHaptics, onRecalibrate)
            }
        }
    }
}

@Composable
private fun ColumnScope.MetalControls(tone: Boolean, haptics: Boolean, onTone: (Boolean) -> Unit, onHaptics: (Boolean) -> Unit, onRecalibrate: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(ROW_GAP_DP.dp)) {
        SwitchRow(RowPlace(first = true, last = false), "Tone", "Pitch rises as metal gets closer.", tone, onChange = onTone)
        SwitchRow(RowPlace(first = false, last = true), "Haptics", "Ticks speed up as metal gets closer.", haptics, onChange = onHaptics)
    }
    ToolButton("Measure again", onRecalibrate, Modifier.fillMaxWidth(), outlined = true)
    AccuracyNote("Finds magnetic metal (iron, steel, magnets) close to the phone. It does not see aluminium, copper, gold or plastic.")
}

@Composable
private fun Gauge(level: () -> Double) {
    val cs = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(180.dp).clearAndSetSemantics { }) {
        val l = level().toFloat().coerceIn(0f, 1f)
        val c = Offset(size.width / 2, size.height - 12.dp.toPx())
        val r = minOf(size.width / 2 - 16.dp.toPx(), size.height - 24.dp.toPx())
        val topLeft = Offset(c.x - r, c.y - r)
        val box = Size(2 * r, 2 * r)
        drawArc(cs.surfaceContainerHighest, 180f, 180f, false, topLeft, box, style = Stroke(18.dp.toPx(), cap = StrokeCap.Round))
        if (l > 0.01f) drawArc(cs.primary, 180f, 180f * l, false, topLeft, box, style = Stroke(18.dp.toPx(), cap = StrokeCap.Round))
        val a = Math.toRadians(180.0 + 180.0 * l)
        drawLine(cs.onSurface, c, Offset(c.x + (r * 0.8f * cos(a)).toFloat(), c.y + (r * 0.8f * sin(a)).toFloat()), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(cs.onSurface, 8.dp.toPx(), c)
    }
}

/**
 * The tone and the ticks that follow the level, only while the screen is started (the audio track is
 * released and the loops end when it stops), and silent below 5% so nothing runs for nothing.
 */
@Composable
private fun MetalFeedback(level: () -> Double, tone: Boolean, haptics: Boolean) {
    val owner = LocalLifecycleOwner.current
    val feel = rememberHaptics()
    LaunchedEffect(tone, haptics, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (tone) launch { playTone(level) }
            if (haptics) launch {
                while (isActive) {
                    val l = level()
                    if (l > 0.08) { feel.tick(); delay((420 - 360 * l).toLong().coerceAtLeast(60)) } else delay(80)
                }
            }
        }
    }
}

private suspend fun playTone(level: () -> Double) = withContext(Dispatchers.Default) {
    val rate = 22_050
    val minimum = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(maxOf(minimum, 4096))
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()
    val generator = ToneGenerator(rate)
    val buffer = ShortArray(rate / 50)
    var playing = false
    try {
        while (isActive) {
            val l = level()
            if (l < 0.05) {
                if (playing) { track.pause(); track.flush(); playing = false }
                delay(40)
            } else {
                if (!playing) { track.play(); playing = true }
                generator.fill(buffer, 200.0 + 1800.0 * l, 0.35)
                track.write(buffer, 0, buffer.size)
            }
        }
    } finally {
        track.release()
    }
}
