package ua.olex.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlinx.coroutines.flow.distinctUntilChanged
import ua.olex.family.ButtonKind
import ua.olex.family.ConnectedChoice
import ua.olex.family.FamilyButton
import ua.olex.family.FamilyReading
import ua.olex.family.PageScaffold
import ua.olex.family.rememberHaptics
import ua.olex.tools.math.Level
import ua.olex.tools.math.LevelCalibration
import ua.olex.tools.math.Vec3
import ua.olex.tools.sensors.ToolSensors

/** Degrees from level of what the mode measures, calibrated for the flat mode. */
internal fun levelDeviation(mode: Int, g: Vec3, calibration: LevelCalibration): Double =
    if (mode == 0) calibration.apply(Level.flat(g)).totalDeg else kotlin.math.abs(Level.onEdge(g))

@Composable
fun LevelTool(sensors: ToolSensors, prefs: ToolPrefs, onBack: () -> Unit) {
    if (!sensors.hasGravity) { MissingSensor("Level", "gravity", onBack); return }
    val flow = remember(sensors) { sensors.gravity() }
    val feed = rememberFeed(flow, Vec3(0.0, 0.0, 9.81))
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var calibration by remember { mutableStateOf(prefs.levelCalibration) }
    var held by rememberHeldVector()
    val messages = remember { ua.olex.family.Messages() }
    val haptics = rememberHaptics()
    // One tick the moment the reading reaches zero (within 0.1 degree), and again after leaving it.
    LaunchedEffect(mode, calibration) {
        snapshotFlow { Level.isLevel(levelDeviation(mode, held ?: feed.raw.value, calibration)) }.distinctUntilChanged().collect { if (it) haptics.confirm() }
    }
    LevelScreen(
        mode = mode, onMode = { mode = it },
        gravity = { held ?: feed.raw.value }, slowGravity = { held ?: feed.slow.value },
        calibration = calibration, held = held != null, calibrated = calibration != LevelCalibration(), note = null, messages = messages,
        onHold = { held = if (held == null) feed.raw.value else null },
        onCalibrate = {
            val g = feed.raw.value
            if (Level.fromFlat(g) > 5.0) messages.show("Put the phone flat on a surface you know is level, face up, then tap Calibrate.")
            else { calibration = LevelCalibration.from(Level.flat(g)).also { prefs.levelCalibration = it }; messages.show("Calibrated: this surface now reads 0.0°."); haptics.confirm() }
        },
        onReset = { calibration = LevelCalibration(); prefs.levelCalibration = calibration; messages.show("Calibration reset.") },
        onBack = onBack,
    )
}

@Composable
fun LevelScreen(
    mode: Int, onMode: (Int) -> Unit, gravity: () -> Vec3, slowGravity: () -> Vec3, calibration: LevelCalibration,
    held: Boolean, calibrated: Boolean, note: String?, onHold: () -> Unit, onCalibrate: () -> Unit, onReset: () -> Unit, onBack: () -> Unit, messages: ua.olex.family.Messages = remember { ua.olex.family.Messages() },
) {
    LaunchedEffect(note) { note?.let(messages::show) }
    PageScaffold("Level", onBack, bottomBar = { ua.olex.family.MessageBar(messages) {} }) {
        ConnectedChoice(listOf("Flat", "Edge"), mode, onMode, Modifier.fillMaxWidth())
        val g = slowGravity()
        Adaptive(visual = { if (mode == 0) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { FlatBubble(gravity, calibration) } else EdgeBubble(gravity) }) {
            if (mode == 0) {
                val t = calibration.apply(Level.flat(g))
                val level = Level.isLevel(t.totalDeg)
                val status = if (level) "Level. " else ""
                FamilyReading(Format.degrees(t.totalDeg), status + "Right edge ${Format.signedDegrees(t.rollDeg)}   Top edge ${Format.signedDegrees(t.pitchDeg)}", good = level)
            } else {
                val a = Level.onEdge(g)
                FamilyReading(Format.degrees(kotlin.math.abs(a)), if (kotlin.math.abs(a) < 0.05) "Level" else if (a > 0) "Turn counter-clockwise" else "Turn clockwise", good = Level.isLevel(a))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FamilyButton(if (held) "Release" else "Hold", onHold, Modifier.weight(1f))
                if (mode == 0) FamilyButton("Calibrate", onCalibrate, Modifier.weight(1f))
            }
            if (mode == 0 && calibrated) FamilyButton("Reset calibration", onReset, Modifier.fillMaxWidth(), kind = ButtonKind.OUTLINED)
            AccuracyNote("Phone sensors are good to about 1\u00B0. Calibrate on a surface you know is flat to remove the phone's own offset.")
        }
    }
}

@Composable
internal fun FlatBubble(gravity: () -> Vec3, calibration: LevelCalibration) {
    val cs = MaterialTheme.colorScheme
    Canvas(Modifier.size(300.dp).clearAndSetSemantics { }) {
        val t = calibration.apply(Level.flat(gravity()))
        val r = size.minDimension / 2
        val bubbleR = 30.dp.toPx()
        val travel = r - bubbleR - 4.dp.toPx()
        // The bubble moves toward the raised side; ten degrees fills the ring.
        var dx = (t.rollDeg / 10.0).toFloat() * travel
        var dy = -(t.pitchDeg / 10.0).toFloat() * travel
        val len = hypot(dx, dy)
        if (len > travel) { dx *= travel / len; dy *= travel / len }
        val level = Level.isLevel(t.totalDeg)
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(cs.outlineVariant, r - 1.dp.toPx(), c, style = Stroke(2.dp.toPx()))
        drawLine(cs.outlineVariant, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.dp.toPx())
        drawLine(cs.outlineVariant, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.dp.toPx())
        drawCircle(if (level) cs.primary else cs.outline, bubbleR + 4.dp.toPx(), c, style = Stroke(if (level) 4.dp.toPx() else 2.dp.toPx()))
        drawCircle(cs.primary, bubbleR, Offset(c.x + dx, c.y + dy))
    }
}

@Composable
private fun EdgeBubble(gravity: () -> Vec3) {
    val cs = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(120.dp).clearAndSetSemantics { }) {
        val a = Level.onEdge(gravity())
        val w = size.width
        val h = 72.dp.toPx()
        val top = (size.height - h) / 2
        val bubbleR = 26.dp.toPx()
        val travel = w / 2 - bubbleR - 8.dp.toPx()
        // Clockwise turn: the bubble rises to the left. Fifteen degrees reaches the end.
        val dx = (-(a / 15.0)).toFloat().coerceIn(-1f, 1f) * travel
        val level = Level.isLevel(a)
        drawRoundRect(cs.outlineVariant, Offset(0f, top), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(h / 2), style = Stroke(2.dp.toPx()))
        val c = Offset(w / 2, size.height / 2)
        for (s in listOf(-1f, 1f)) drawLine(if (level) cs.primary else cs.outline, Offset(c.x + s * (bubbleR + 6.dp.toPx()), top + 8.dp.toPx()), Offset(c.x + s * (bubbleR + 6.dp.toPx()), top + h - 8.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
        drawCircle(cs.primary, bubbleR, Offset(c.x + dx, c.y))
    }
}
