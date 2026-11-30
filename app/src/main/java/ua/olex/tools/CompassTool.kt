package ua.olex.tools

import android.Manifest
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import ua.olex.family.EntryIcon
import ua.olex.family.FamilyRow
import ua.olex.family.Glyph
import ua.olex.family.PageScaffold
import ua.olex.family.RowPlace
import ua.olex.family.SwitchRow
import ua.olex.tools.math.Compass
import ua.olex.tools.sensors.ApproximateLocation
import ua.olex.tools.sensors.Declination
import ua.olex.tools.sensors.HeadingSample
import ua.olex.tools.sensors.ToolSensors
import ua.olex.tools.sensors.smoothedHeading
import ua.olex.tools.sensors.trueHeading

/** What the compass points to, and why. */
sealed interface NorthMode {
    data object Magnetic : NorthMode
    data object NeedsPermission : NorthMode
    data object NoLocation : NorthMode
    data class True(val declination: Double) : NorthMode
}

@Composable
fun CompassTool(sensors: ToolSensors, prefs: ToolPrefs, onBack: () -> Unit) {
    if (!sensors.hasCompass) { MissingSensor("Compass", "rotation and magnetic field", onBack); return }
    val context = LocalContext.current
    val location = remember(context) { ApproximateLocation(context) }
    var wantTrue by remember { mutableStateOf(prefs.trueNorth) }
    var granted by remember { mutableStateOf(location.granted) }
    var declination by remember { mutableStateOf<Double?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        wantTrue = ok
        prefs.trueNorth = ok
    }
    LaunchedEffect(wantTrue, granted) {
        declination = if (wantTrue && granted) location.lastKnown()?.let { Declination.at(it, System.currentTimeMillis()) } else null
    }
    val north = when {
        !wantTrue -> NorthMode.Magnetic
        !granted -> NorthMode.NeedsPermission
        declination == null -> NorthMode.NoLocation
        else -> NorthMode.True(declination!!)
    }
    val feed = rememberFeed(remember(sensors) { sensors.heading().smoothedHeading(0.25) }, HeadingSample(0.0, SensorManager.SENSOR_STATUS_UNRELIABLE, true))
    CompassScreen(
        heading = { feed.raw.value.trueHeading((north as? NorthMode.True)?.declination) },
        slow = feed.slow.value, north = north,
        onTrueNorth = { on ->
            if (on && !granted) launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            else { wantTrue = on; prefs.trueNorth = on }
        },
        onBack = onBack,
    )
}

@Composable
fun CompassScreen(heading: () -> Double, slow: HeadingSample, north: NorthMode, onTrueNorth: (Boolean) -> Unit, onBack: () -> Unit) {
    PageScaffold("Compass", onBack) {
        val shown = slow.trueHeading((north as? NorthMode.True)?.declination)
        Adaptive(visual = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Dial(heading) } }) {
            BigReading(Format.heading(shown), Compass.cardinal(shown) + if (!slow.flat) "  (back of the phone)" else "")
            if (slow.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
                FamilyRow(RowPlace.Alone, "Calibrate the compass", "Move the phone in a figure eight a few times, away from metal and magnets.", leading = { EntryIcon(Glyph.COMPASS_CALIBRATION) })
            }
            SwitchRow(RowPlace.Alone, "True north", when (north) {
                NorthMode.Magnetic -> "Showing magnetic north. Turn on to correct for declination."
                NorthMode.NeedsPermission -> "Needs the approximate location permission to know your declination."
                NorthMode.NoLocation -> "No recent location yet, showing magnetic north."
                is NorthMode.True -> "Corrected by ${Format.signedDegrees(north.declination)} for your region."
            }, checked = north is NorthMode.True || north == NorthMode.NoLocation, onChange = onTrueNorth)
            AccuracyNote(when {
                slow.accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "The sensor reports high accuracy. Metal, speakers and cases still bend a compass."
                slow.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "The sensor reports medium accuracy; a few degrees of error are normal."
                else -> "The sensor reports low accuracy: do not trust this heading until it is calibrated."
            })
        }
    }
}

@Composable
private fun Dial(heading: () -> Double) {
    val cs = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleLarge.copy(color = cs.onSurface)
    val north = MaterialTheme.typography.titleLarge.copy(color = cs.error)
    Canvas(Modifier.size(300.dp).clearAndSetSemantics { }) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2 - 4.dp.toPx()
        // The card turns against the heading; the pointer at the top stays.
        rotate(-heading().toFloat(), pivot = c) {
            drawCircle(cs.outlineVariant, r, c, style = Stroke(2.dp.toPx()))
            for (d in 0 until 360 step 10) {
                val long = d % 90 == 0
                val tick = if (long) 0f else if (d % 30 == 0) 14.dp.toPx() else 8.dp.toPx()
                rotate(d.toFloat(), pivot = c) {
                    if (!long) drawLine(cs.outline, Offset(c.x, c.y - r), Offset(c.x, c.y - r + tick), 2.dp.toPx(), StrokeCap.Round)
                }
            }
            for ((i, letter) in listOf("N", "E", "S", "W").withIndex()) {
                val layout = measurer.measure(letter, if (i == 0) north else style)
                rotate(i * 90f, pivot = c) {
                    drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - r + 12.dp.toPx()))
                }
            }
        }
        val pointer = Path().apply {
            moveTo(c.x, c.y - r - 2.dp.toPx()); lineTo(c.x - 9.dp.toPx(), c.y - r + 22.dp.toPx()); lineTo(c.x + 9.dp.toPx(), c.y - r + 22.dp.toPx()); close()
        }
        drawPath(pointer, cs.primary)
        drawCircle(cs.primary, 6.dp.toPx(), c)
    }
}
