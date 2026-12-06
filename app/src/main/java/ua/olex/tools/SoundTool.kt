package ua.olex.tools

import android.Manifest
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.flow.flow
import ua.olex.family.EmptyState
import ua.olex.family.EntryIcon
import ua.olex.family.FamilyButton
import ua.olex.family.FamilyGroup
import ua.olex.family.FamilyReading
import ua.olex.family.FamilyRow
import ua.olex.family.FamilySlider
import ua.olex.family.Glyph
import ua.olex.family.PageScaffold
import ua.olex.family.StatGrid
import ua.olex.tools.math.SoundMeter
import ua.olex.tools.math.SoundSession

data class SoundState(val current: Double, val average: Double, val max: Double, val graph: List<Double>, val failed: Boolean = false) {
    companion object { val Empty = SoundState(Double.NaN, Double.NaN, Double.NaN, emptyList()) }
}

@Composable
fun SoundTool(services: ToolServices, onCalibrate: () -> Unit, onBack: () -> Unit) {
    PermissionGate(Manifest.permission.RECORD_AUDIO, "Sound", Glyph.MIC, "Microphone access",
        "Sound measures the level around you. The microphone is on only while this page is open, and nothing is recorded or saved.", onBack = onBack) {
        val offset = remember { services.prefs.soundOffset }
        val meter = remember { SoundMeter(sampleRate = services.microphone.sampleRate, offsetDb = offset.toDouble()) }
        val session = remember { SoundSession() }
        var generation by remember { mutableIntStateOf(0) }
        val flow = remember(services.microphone, generation) {
            flow {
                session.reset(); meter.reset()
                services.microphone.blocks().collect { block ->
                    var any = false
                    for (db in meter.add(block)) { session.add(db); any = true }
                    if (any) emit(SoundState(session.current, session.average, session.max, session.graph))
                }
            }
        }
        val feed = rememberFeed(flow, SoundState.Empty, sampleMs = 125)
        SoundScreen(if (feed.error.value != null) SoundState.Empty.copy(failed = true) else feed.slow.value, offset, onReset = { generation++ }, onCalibrate = onCalibrate, onBack = onBack)
    }
}

@Composable
fun SoundScreen(state: SoundState, offset: Int, onReset: () -> Unit, onCalibrate: () -> Unit, onBack: () -> Unit) {
    PageScaffold("Sound", onBack) {
        if (state.failed) {
            EmptyState(Glyph.MIC, "Microphone unavailable", "Another app may be using it. Close that app and open Sound again.")
            return@PageScaffold
        }
        FamilyReading(if (state.current.isNaN()) "Listening" else String.format(Locale.US, "%.0f dB(A)", state.current), "Approximate")
        Graph(state.graph)
        fun value(db: Double) = if (db.isFinite()) String.format(Locale.US, "%.0f dB(A)", db) else "Waiting"
        StatGrid("Average" to value(state.average), "Loudest" to value(state.max))
        FamilyButton("Reset", onReset, Modifier.fillMaxWidth())
        FamilyGroup(null, listOf { place ->
            FamilyRow(place, "Calibration", "Offset ${if (offset > 0) "+" else ""}$offset dB. Compare with a sound meter you trust.", leading = { EntryIcon(Glyph.TUNE) }, onClick = onCalibrate)
        })
        AccuracyNote("Phone microphones are not calibrated: readings are approximate and can be several dB off, and very loud sounds clip.")
    }
}

/** The last 60 seconds, one point per second, 30 to 110 dB. */
@Composable
private fun Graph(values: List<Double>) {
    val cs = MaterialTheme.colorScheme
    val description = if (values.isEmpty()) "Level graph, no data yet"
        else String.format(Locale.US, "Level over the last %d seconds, from %.0f to %.0f dB(A)", values.size, values.min(), values.max())
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Column(Modifier.height(140.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceAround) {
            listOf(100, 80, 60, 40).forEach { mark ->
                androidx.compose.material3.Text("$mark", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
        Canvas(Modifier.weight(1f).height(140.dp).semantics { contentDescription = description }) {
        val lo = 30.0; val hi = 110.0
        fun y(db: Double) = (size.height * (1 - ((db - lo) / (hi - lo)).coerceIn(0.0, 1.0))).toFloat()
        for (g in listOf(40.0, 60.0, 80.0, 100.0)) drawLine(cs.outlineVariant, Offset(0f, y(g)), Offset(size.width, y(g)), 1.dp.toPx())
        if (values.size >= 2) {
            val step = size.width / 59f
            val start = size.width - step * (values.size - 1)
            val path = Path()
            values.forEachIndexed { i, v -> val p = Offset(start + step * i, y(v)); if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
            drawPath(path, cs.primary, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    }
    androidx.compose.material3.Text("Last 60 seconds · dB(A)", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
}

@Composable
fun SoundCalibrationScreen(offset: Int, onChange: (Int) -> Unit, onBack: () -> Unit) {
    PageScaffold("Calibration", onBack) {
        FamilyReading((if (offset > 0) "+" else "") + offset + " dB", "Added to the microphone level")
        FamilySlider("Calibration offset", "$offset dB", offset.toFloat(), { onChange(Math.round(it)) }, range = 60f..120f)
        AccuracyNote("Put the phone next to a sound meter you trust, play a steady sound, and move this until both agree. The default is a typical starting point, not a measurement of your phone.")
    }
}
