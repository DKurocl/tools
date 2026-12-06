package ua.olex.tools

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import kotlin.math.cos
import kotlin.math.sin
import ua.olex.family.Glyph
import ua.olex.tools.math.LevelCalibration
import ua.olex.tools.math.MagnifierFilter
import ua.olex.tools.math.MeasureMode
import ua.olex.tools.math.MetalReading
import ua.olex.tools.math.TorchLevels
import ua.olex.tools.math.Vec3
import ua.olex.tools.sensors.HeadingSample

/** Every screen of the app in its states, with sample data: what the gallery renders and what the checks walk. */
object Screens {
    private fun g(rollDeg: Double, pitchDeg: Double): Vec3 {
        val r = Math.toRadians(rollDeg); val p = Math.toRadians(pitchDeg)
        return Vec3(9.81 * sin(r), 9.81 * sin(p), 9.81 * cos(r) * cos(p))
    }

    private fun perspective() = FloatArray(16).also { it[0] = 1.6f; it[5] = 1.2f; it[10] = -1.001f; it[11] = -1f; it[14] = -0.1f }
    private val unit = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
    private fun ar(vararg p: Vec3, tracking: Boolean = true) = ArSnapshot(tracking, tracking, null, p.toList(), unit, perspective(), 760, 1013)

    @Composable
    private fun measure(mode: MeasureMode, tracking: Boolean, hint: String?, snapshot: ArSnapshot) {
        val shot = snapshot.let { ArSnapshot(tracking, tracking, hint, it.points, it.view, it.projection, it.width, it.height) }
        MeasureScreen({ Box(Modifier.fillMaxSize().background(Color(0xFF6E7681))) }, { shot }, shot, mode, false, null, {}, {}, {}, {}, {}, {}, {})
    }

    private val items = listOf(
        SensorItem("1|Accelerometer", "LSM6DSV Accelerometer", "Accelerometer, STMicroelectronics"),
        SensorItem("2|Magnetometer", "AK09918 Magnetometer", "Magnetic field, AKM"),
        SensorItem("3|Gyroscope", "LSM6DSV Gyroscope", "Gyroscope, STMicroelectronics"),
        SensorItem("4|Light", "TCS3701 Light", "Light, ams"),
        SensorItem("5|Proximity", "TCS3701 Proximity", "Proximity, ams"),
        SensorItem("6|Pressure", "LPS22HH Barometer", "Pressure, STMicroelectronics"),
    )

    val all: List<Pair<String, @Composable () -> Unit>> = listOf<Pair<String, @Composable () -> Unit>>(
        "home" to { HomeScreen {} },
        "level-flat" to { LevelScreen(0, {}, { g(2.1, -1.4) }, { g(2.1, -1.4) }, LevelCalibration(), false, false, null, {}, {}, {}, {}) },
        "level-flat-level" to { LevelScreen(0, {}, { g(0.0, 0.0) }, { g(0.0, 0.0) }, LevelCalibration(), true, true, "Calibrated: this surface now reads 0.0\u00B0.", {}, {}, {}, {}) },
        "level-edge" to { LevelScreen(1, {}, { Vec3(-1.0, 9.76, 0.0) }, { Vec3(-1.0, 9.76, 0.0) }, LevelCalibration(), false, false, null, {}, {}, {}, {}) },
        "angle" to { AngleScreen({ Vec3(0.0, 2.9, 9.37) }, { Vec3(0.0, 2.9, 9.37) }, null, false, {}, {}, {}) },
        "angle-zero" to { AngleScreen({ Vec3(0.0, 2.9, 9.37) }, { Vec3(0.0, 2.9, 9.37) }, 10.0, true, {}, {}, {}) },
        "compass" to { CompassScreen({ 274.0 }, HeadingSample(274.0, 3, true), NorthMode.Magnetic, {}, {}) },
        "compass-true-low" to { CompassScreen({ 55.6 }, HeadingSample(48.0, 1, true), NorthMode.True(7.6), {}, {}) },
        "compass-permission" to { CompassScreen({ 12.0 }, HeadingSample(12.0, 2, false), NorthMode.NeedsPermission, {}, {}) },
        "light" to { LightScreen(LuxSnapshot(482.0, 310.0, 1260.0), {}, {}) },
        "light-waiting" to { LightScreen(LuxSnapshot.Empty, {}, {}) },
        "metal-measuring" to { MetalScreen(MetalState(0.6, Double.NaN, Double.NaN, null), { 0.0 }, true, true, {}, {}, {}, {}) },
        "metal-found" to { MetalScreen(MetalState(1.0, 46.2, 80.4, MetalReading(80.4, 34.2, 0.57, 1226.0)), { 0.57 }, true, false, {}, {}, {}, {}) },
        "sensors" to { SensorsScreen(items, {}, {}) },
        "sensor-detail" to {
            SensorDetailScreen(SensorDetail("LSM6DSV Accelerometer", listOf("Type" to "Accelerometer", "Vendor" to "STMicroelectronics", "Range" to "78.45 m/s\u00B2",
                "Resolution" to "0.0023 m/s\u00B2", "Power" to "0.18 mA", "Fastest rate" to "2.5 ms", "Wakes the phone" to "No"), listOf("x", "y", "z"), "m/s\u00B2"), listOf(0.021f, 2.904f, 9.371f), {})
        },
        "sensors-empty" to { SensorsScreen(emptyList(), {}, {}) },
        "sensors-long" to { SensorsScreen(listOf(SensorItem("long", "Uncalibrated secondary magnetic field sensor", "Magnetic field, integrated environmental sensor controller")), {}, {}) },
        "sensor-detail-long" to { SensorDetailScreen(SensorDetail("Uncalibrated secondary magnetic field sensor", listOf("Vendor" to "Integrated environmental sensor controller"), listOf("Uncalibrated magnetic field strength"), "microteslas"), null, {}) },
        "measure-permission" to { PermissionPage("Measure", Glyph.STRAIGHTEN, "Camera access", "Measure places points on the surfaces the camera sees. The camera is on only while this page is open, and nothing is saved unless you tap Save.", "Allow", false, {}, {}, {}) },
        "measure-denied" to { PermissionPage("Measure", Glyph.STRAIGHTEN, "Camera access", "", "Allow", true, {}, {}, {}) },
        "ar-checking" to { ArUnavailablePage(ArState.Checking) {} },
        "ar-unknown" to { ArUnavailablePage(ArState.Unknown) {} },
        "ar-update" to { ArUnavailablePage(ArState.TooOld) {} },
        "camera-error" to { CameraUnavailable({}, {}) },
        "magnifier-permission" to { PermissionPage("Magnifier", Glyph.ZOOM_IN, "Camera access", "The magnifier shows what the back camera sees, larger. The camera is on only while this page is open, and a frozen frame stays private until you tap Save.", "Allow", false, {}, {}, {}) },
        "torch-missing" to { MissingSensor("Torch", "flash") {} },
        "compass-no-location" to { CompassScreen({ 12.0 }, HeadingSample(12.0, 2, false), NorthMode.NoLocation, {}, {}) },
        "missing-sensor" to { MissingSensor("Level", "gravity") {} },
        "measure-distance" to { measure(MeasureMode.Distance, true, null, ar(Vec3(-0.35, -0.2, -1.2), Vec3(0.3, -0.15, -1.2), Vec3(0.35, 0.3, -1.4))) },
        "measure-area" to { measure(MeasureMode.Area, true, null, ar(Vec3(-0.4, -0.4, -1.5), Vec3(0.4, -0.4, -1.5), Vec3(0.4, 0.35, -1.5), Vec3(-0.4, 0.35, -1.5))) },
        "measure-height" to { measure(MeasureMode.Height, true, null, ar(Vec3(0.1, -0.6, -1.6), Vec3(0.1, 0.5, -1.6))) },
        "measure-searching" to { measure(MeasureMode.Distance, false, "Move the phone slowly to find surfaces", ar()) },
        "ar-missing" to { ArUnavailablePage(ArState.NotInstalled) {} },
        "ar-unsupported" to { ArUnavailablePage(ArState.NotSupported) {} },
        "sound" to { SoundScreen(SoundState(58.0, 54.0, 71.0, List(60) { 52.0 + 8 * sin(it / 5.0) + (it % 7) }), 90, {}, {}, {}) },
        "sound-listening" to { SoundScreen(SoundState.Empty, 90, {}, {}, {}) },
        "sound-failed" to { SoundScreen(SoundState.Empty.copy(failed = true), 90, {}, {}, {}) },
        "sound-calibration" to { SoundCalibrationScreen(86, {}, {}) },
        "permission-mic" to { PermissionPage("Sound", Glyph.MIC, "Microphone access", "Sound measures the level around you. The microphone is on only while this page is open, and nothing is recorded or saved.", "Allow", false, {}, {}, {}) },
        "permission-denied" to { PermissionPage("Magnifier", Glyph.ZOOM_IN, "Camera access", "x", "Allow", true, {}, {}, {}) },
        "torch-off" to { TorchScreen(false, TorchLevels(5), 3, 0, {}, {}, {}, {}) },
        "torch-on" to { TorchScreen(true, TorchLevels(5), 4, 0, {}, {}, {}, {}) },
        "torch-sos" to { TorchScreen(true, TorchLevels(5), 5, 1, {}, {}, {}, {}) },
        "torch-single" to { TorchScreen(false, TorchLevels(1), 1, 0, {}, {}, {}, {}) },
        "magnifier" to { MagnifierScreen({ Box(Modifier.fillMaxSize().background(Color(0xFF8A8F98))) }, null, MagnifierFilter.Normal, 8f, 2.5f, {}, true, false, {}, {}, null, {}, {}, {}) },
        "magnifier-frozen" to {
            val shot = remember { ImageBitmap(300, 400).also { b -> Canvas(b).drawRect(androidx.compose.ui.geometry.Rect(0f, 0f, 300f, 400f), Paint().apply { color = Color(0xFFDDE3EA) }) } }
            MagnifierScreen({}, shot, MagnifierFilter.HighContrast, 1f, 4f, {}, true, false, {}, {}, "Saved to Pictures/Tools.", {}, {}, {})
        },
    ).let { pages ->
        pages + pages.filter { it.first == "magnifier" || it.first == "magnifier-frozen" }.map { (name, page) -> "$name-controls" to page }
    }

}
