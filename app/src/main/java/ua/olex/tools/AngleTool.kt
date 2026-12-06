package ua.olex.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import ua.olex.family.ButtonKind
import ua.olex.family.FamilyButton
import ua.olex.family.FamilyReading
import ua.olex.family.PageScaffold
import ua.olex.family.rememberHaptics
import ua.olex.tools.math.Inclinometer
import ua.olex.tools.math.Vec3
import ua.olex.tools.sensors.ToolSensors

@Composable
fun AngleTool(sensors: ToolSensors, onBack: () -> Unit) {
    if (!sensors.hasGravity) { MissingSensor("Angle", "gravity", onBack); return }
    val feed = rememberFeed(remember(sensors) { sensors.gravity() }, Vec3(0.0, 9.81, 0.0))
    var zero by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Double?>(null) }
    var held by rememberHeldVector()
    val haptics = rememberHaptics()
    AngleScreen(
        gravity = { held ?: feed.raw.value }, slowGravity = { held ?: feed.slow.value }, zero = zero, held = held != null,
        onZero = { zero = if (zero == null) Inclinometer.edge(held ?: feed.raw.value) else null; haptics.confirm() },
        onHold = { held = if (held == null) feed.raw.value else null }, onBack = onBack,
    )
}

/** Angle of the phone's long edge from horizontal; with a zero set, the difference from it. */
@Composable
fun AngleScreen(gravity: () -> Vec3, slowGravity: () -> Vec3, zero: Double?, held: Boolean, onZero: () -> Unit, onHold: () -> Unit, onBack: () -> Unit) {
    PageScaffold("Angle", onBack) {
        val absolute = Inclinometer.edge(slowGravity())
        val shown = if (zero == null) absolute else Inclinometer.relative(absolute, zero)
        Adaptive(visual = { Protractor(gravity, zero) }) {
            FamilyReading(Format.degrees(shown), if (zero == null) "Slope ${Format.percentSlope(shown)}" else "From zero set at ${Format.degrees(zero)}   Slope ${Format.percentSlope(shown)}")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FamilyButton(if (held) "Release" else "Hold", onHold, Modifier.weight(1f))
                FamilyButton(if (zero == null) "Set zero" else "Clear zero", onZero, Modifier.weight(1f), kind = if (zero != null) ButtonKind.OUTLINED else ButtonKind.TONAL)
            }
            AccuracyNote("Lay the long edge of the phone along the surface, screen facing out. Phone sensors are good to about 1\u00B0.")
        }
    }
}

@Composable
private fun Protractor(gravity: () -> Vec3, zero: Double?) {
    val cs = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(220.dp).clearAndSetSemantics { }) {
        val abs = Inclinometer.edge(gravity())
        val shown = if (zero == null) abs else Inclinometer.relative(abs, zero)
        // A half disc opening to the right: 0 degrees is the horizontal baseline, 90 straight up and down.
        val r = 100.dp.toPx()
        val c = Offset(size.width / 2 - r / 2, size.height / 2)
        drawArc(cs.outlineVariant, -90f, 180f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        drawLine(cs.outlineVariant, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 2.dp.toPx(), StrokeCap.Round)
        for (d in -90..90 step 15) {
            val rad = Math.toRadians(d.toDouble())
            val inner = r - if (d % 45 == 0) 14.dp.toPx() else 8.dp.toPx()
            drawLine(cs.outline, Offset(c.x + (inner * cos(rad)).toFloat(), c.y - (inner * sin(rad)).toFloat()), Offset(c.x + (r * cos(rad)).toFloat(), c.y - (r * sin(rad)).toFloat()), 2.dp.toPx(), StrokeCap.Round)
        }
        // The baseline, and the needle that follows the reading (up is positive).
        drawLine(cs.outlineVariant, c, Offset(c.x + r, c.y), 1.dp.toPx())
        rotate(-shown.toFloat(), pivot = c) {
            drawLine(cs.primary, c, Offset(c.x + r - 4.dp.toPx(), c.y), 6.dp.toPx(), StrokeCap.Round)
        }
        drawCircle(cs.primary, 8.dp.toPx(), c)
    }
}
