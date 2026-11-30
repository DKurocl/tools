package ua.olex.tools.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager

/**
 * The traces here are synthetic: generated from known geometry (a phone tilted by a known angle, a
 * turn to a known heading), not recorded from a phone. They check that readings follow the events and
 * that every listener is gone once collection stops.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ToolSensorsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(SensorManager::class.java)
    private val shadow: ShadowSensorManager = shadowOf(manager)
    private val sensors = ToolSensors(manager)

    private fun add(type: Int): Sensor = ShadowSensor.newInstance(type).also { shadow.addSensor(it) }

    private fun event(sensor: Sensor, vararg values: Float, accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH): SensorEvent {
        val ctor = SensorEvent::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType).apply { isAccessible = true }
        val e = ctor.newInstance(values.size)
        System.arraycopy(values, 0, e.values, 0, values.size)
        e.sensor = sensor
        e.accuracy = accuracy
        e.timestamp = 1L
        return e
    }

    @Test fun missingSensorsAreReportedAndFlowsAreEmpty() = runTest {
        assertFalse(sensors.hasGravity)
        assertFalse(sensors.hasCompass)
        assertFalse(sensors.hasLight)
        assertTrue(sensors.gravity().toList().isEmpty())
        assertTrue(sensors.lux().toList().isEmpty())
        assertTrue(sensors.heading().toList().isEmpty())
    }

    @Test fun gravityFollowsEventsAndTheListenerIsRemovedOnCancel() = runTest(UnconfinedTestDispatcher()) {
        val s = add(Sensor.TYPE_GRAVITY)
        val seen = mutableListOf<ua.olex.tools.math.Vec3>()
        val job = launch { sensors.gravity().collect { seen += it } }
        assertEquals(1, shadow.listeners.size)
        // Synthetic trace: tilt the right edge down by 0, 5 and 10 degrees.
        for (deg in listOf(0.0, 5.0, 10.0)) {
            val r = Math.toRadians(deg)
            shadow.sendSensorEventToListeners(event(s, (9.81 * sin(r)).toFloat(), 0f, (9.81 * cos(r)).toFloat()))
        }
        assertEquals(3, seen.size)
        assertEquals(0.0, ua.olex.tools.math.Level.flat(seen[0]).rollDeg, 0.01)
        assertEquals(5.0, ua.olex.tools.math.Level.flat(seen[1]).rollDeg, 0.01)
        assertEquals(10.0, ua.olex.tools.math.Level.flat(seen[2]).rollDeg, 0.01)
        job.cancel()
        assertTrue("listener left registered", shadow.listeners.isEmpty())
    }

    @Test fun accelerometerFallbackIsSmoothed() = runTest(UnconfinedTestDispatcher()) {
        val s = add(Sensor.TYPE_ACCELEROMETER)
        val seen = mutableListOf<ua.olex.tools.math.Vec3>()
        val job = launch { sensors.gravity().collect { seen += it } }
        shadow.sendSensorEventToListeners(event(s, 0f, 0f, 10f))
        shadow.sendSensorEventToListeners(event(s, 0f, 0f, 0f))
        assertEquals(10.0, seen[0].z, 1e-6)
        assertEquals(8.0, seen[1].z, 1e-6) // 10 + 0.2 * (0 - 10)
        job.cancel()
        assertTrue(shadow.listeners.isEmpty())
    }

    @Test fun luxIsTheFirstValue() = runTest(UnconfinedTestDispatcher()) {
        val s = add(Sensor.TYPE_LIGHT)
        val seen = mutableListOf<Double>()
        val job = launch { sensors.lux().collect { seen += it } }
        shadow.sendSensorEventToListeners(event(s, 120f))
        shadow.sendSensorEventToListeners(event(s, 480.5f))
        assertEquals(listOf(120.0, 480.5), seen)
        job.cancel()
        assertTrue(shadow.listeners.isEmpty())
    }

    @Test fun headingCombinesRotationVectorAndFieldAccuracy() = runTest(UnconfinedTestDispatcher()) {
        val rotation = add(Sensor.TYPE_ROTATION_VECTOR)
        val field = add(Sensor.TYPE_MAGNETIC_FIELD)
        assertTrue(sensors.hasCompass)
        val seen = mutableListOf<HeadingSample>()
        val job = launch { sensors.heading().collect { seen += it } }
        shadow.sendSensorEventToListeners(event(field, 20f, 0f, -40f, accuracy = SensorManager.SENSOR_STATUS_ACCURACY_LOW))
        // Synthetic trace: the phone lies flat and turns clockwise to 0, 90 and 200 degrees.
        for (heading in listOf(0.0, 90.0, 200.0)) {
            val half = Math.toRadians(-heading) / 2
            shadow.sendSensorEventToListeners(event(rotation, 0f, 0f, sin(half).toFloat(), cos(half).toFloat(), accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH))
        }
        assertEquals(3, seen.size)
        assertEquals(listOf(0.0, 90.0, 200.0), seen.map { Math.round(it.magneticDeg * 10) / 10.0 })
        assertTrue(seen.all { it.flat })
        assertTrue(seen.all { it.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW })
        assertTrue("compass sensors registered", shadow.listeners.isNotEmpty())
        job.cancel()
        assertTrue("listener left registered", shadow.listeners.isEmpty())
    }

    @Test fun trueHeadingUsesDeclinationOnlyWhenKnown() {
        val h = HeadingSample(355.0, SensorManager.SENSOR_STATUS_ACCURACY_HIGH, true)
        assertEquals(355.0, h.trueHeading(null), 1e-9)
        assertEquals(2.5, h.trueHeading(7.5), 1e-9)
    }

    @Test fun failingRegistrationSurfacesAsAnError() = runTest(UnconfinedTestDispatcher()) {
        val s = add(Sensor.TYPE_LIGHT)
        shadow.setForceListenersToFail(true)
        val e = runCatching { sensors.readings(s).toList() }.exceptionOrNull()
        assertTrue(e is IllegalStateException)
        shadow.setForceListenersToFail(false)
    }

    @Test fun catalogListsEverySensorByTypeAndName() {
        val a = ShadowSensor.newInstance(Sensor.TYPE_LIGHT).also { shadowOf(it).setName("Light B"); shadow.addSensor(it) }
        val b = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER).also { shadowOf(it).setName("Accel"); shadowOf(it).setMaximumRange(78.4f); shadow.addSensor(it) }
        val c = ShadowSensor.newInstance(Sensor.TYPE_LIGHT).also { shadowOf(it).setName("Light A"); shadow.addSensor(it) }
        val names = sensors.catalog().map { it.name }
        assertEquals(listOf("Accel", "Light A", "Light B"), names)
        val accel = sensors.catalog().first()
        assertEquals(78.4f, accel.range, 0.001f)
        assertEquals(3, accel.valueCount)
        assertEquals(1, sensors.catalog().last().valueCount)
        assertThrows(NoSuchElementException::class.java) { sensors.catalog().first { it.name == "Missing" } }
        assertTrue(a.type == c.type && b.type != a.type)
    }

    @Test fun smoothedHeadingCrossesNorthTheShortWay() = runTest {
        val input = kotlinx.coroutines.flow.flowOf(350.0, 10.0, 10.0).let { f ->
            kotlinx.coroutines.flow.flow { f.collect { emit(HeadingSample(it, 3, true)) } }
        }
        val out = input.smoothedHeading(0.25).toList().map { it.magneticDeg }
        assertEquals(350.0, out[0], 1e-9)
        assertEquals(355.0, out[1], 1e-9)
        assertEquals(358.75, out[2], 1e-9) // 355 + 0.25 * 15
    }
}

class TorchToggleTest {
    private class Fake(override val maxLevel: Int = 5, override val defaultLevel: Int = 3) : TorchHardware {
        var state = false; var lit = 0
        val calls = mutableListOf<String>()
        override val isOn get() = state
        override val level get() = if (state) lit else 1
        override fun on(level: Int) { state = true; lit = level; calls += "on $level" }
        override fun off() { state = false; calls += "off" }
        override fun listen(listener: (Boolean, Int) -> Unit) = AutoCloseable { }
    }

    @org.junit.Test fun toggleSwitchesOnAtTheDefaultLevelThenOff() {
        val t = Fake()
        t.toggle()
        org.junit.Assert.assertEquals(listOf("on 3"), t.calls)
        t.toggle()
        org.junit.Assert.assertEquals(listOf("on 3", "off"), t.calls)
    }
}
