package ua.olex.tools.sensors

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import ua.olex.tools.math.Compass
import ua.olex.tools.math.Orientation
import ua.olex.tools.math.Vec3

/** One raw sensor event: a copy of the values, the accuracy constant and the time. */
class Reading(val values: FloatArray, val accuracy: Int, val timestampNs: Long) {
    fun vec() = Vec3(values[0].toDouble(), values[1].toDouble(), values[2].toDouble())
}

/** Magnetic heading from the rotation vector, with the field sensor's accuracy (SensorManager.SENSOR_STATUS_*). */
data class HeadingSample(val magneticDeg: Double, val accuracy: Int, val flat: Boolean)

data class MagneticSample(val field: Vec3, val accuracy: Int)

/**
 * Every sensor this app reads, as flows. A listener is registered when a flow starts being collected
 * and unregistered the moment collection stops, so a tool that leaves the screen cannot leak a
 * sensor; nothing here keeps a reference of its own. Rates are SENSOR_DELAY_UI: smooth to draw, never
 * the fastest.
 */
class ToolSensors(private val manager: SensorManager) {
    fun has(type: Int) = manager.getDefaultSensor(type) != null

    val hasGravity get() = has(Sensor.TYPE_GRAVITY) || has(Sensor.TYPE_ACCELEROMETER)
    val hasCompass get() = has(Sensor.TYPE_ROTATION_VECTOR) && has(Sensor.TYPE_MAGNETIC_FIELD)
    val hasLight get() = has(Sensor.TYPE_LIGHT)
    val hasMagnetic get() = has(Sensor.TYPE_MAGNETIC_FIELD)

    /** Gravity in device axes (m/s^2). The gravity sensor when there is one, else the accelerometer smoothed. */
    fun gravity(): Flow<Vec3> {
        manager.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { s -> return readings(s).mapVec() }
        val accel = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return emptyFlow()
        return readings(accel).smoothed(0.2)
    }

    fun magneticField(): Flow<MagneticSample> {
        val s = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) ?: return emptyFlow()
        return readings(s).mapTo { MagneticSample(it.vec(), it.accuracy) }
    }

    /** Ambient light in lux. */
    fun lux(): Flow<Double> {
        val s = manager.getDefaultSensor(Sensor.TYPE_LIGHT) ?: return emptyFlow()
        return readings(s).mapTo { it.values[0].toDouble() }
    }

    /** Magnetic heading of the phone's pointer (see [Orientation.heading]); the field sensor supplies the accuracy. */
    fun heading(): Flow<HeadingSample> {
        val rotation = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return emptyFlow()
        val field = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) ?: return emptyFlow()
        return callbackFlow {
            var accuracy = SensorManager.SENSOR_STATUS_UNRELIABLE
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor.type) {
                        Sensor.TYPE_MAGNETIC_FIELD -> accuracy = event.accuracy
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            val v = event.values
                            val w = if (v.size > 3) v[3].toDouble() else kotlin.math.sqrt(maxOf(0.0, 1.0 - v[0] * v[0] - v[1] * v[1] - v[2] * v[2]))
                            val m = Orientation.matrix(v[0].toDouble(), v[1].toDouble(), v[2].toDouble(), w)
                            trySend(HeadingSample(Orientation.heading(m), accuracy, Orientation.isFlat(m)))
                        }
                    }
                }
                override fun onAccuracyChanged(sensor: Sensor, a: Int) {
                    if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) accuracy = a
                }
            }
            val ok = manager.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI) &&
                manager.registerListener(listener, field, SensorManager.SENSOR_DELAY_UI)
            if (!ok) { manager.unregisterListener(listener); close(IllegalStateException("Could not register the compass sensors")) }
            awaitClose { manager.unregisterListener(listener) }
        }.conflate()
    }

    /** Raw events of any one sensor, for the Sensors page. */
    fun readings(sensor: Sensor, delay: Int = SensorManager.SENSOR_DELAY_UI): Flow<Reading> = callbackFlow {
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) { trySend(Reading(event.values.copyOf(), event.accuracy, event.timestamp)) }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        if (!manager.registerListener(listener, sensor, delay)) { manager.unregisterListener(listener); close(IllegalStateException("Could not register ${sensor.name}")) }
        awaitClose { manager.unregisterListener(listener) }
    }.conflate()

    /** Every sensor of the phone, by type then name. */
    fun catalog(): List<SensorInfo> = manager.getSensorList(Sensor.TYPE_ALL).map(::SensorInfo).sortedWith(compareBy({ it.sensor.type }, { it.sensor.name }))
}

private fun Flow<Reading>.mapVec(): Flow<Vec3> = mapTo { it.vec() }

private fun <T> Flow<Reading>.mapTo(f: (Reading) -> T): Flow<T> = map(f)

private fun Flow<Reading>.smoothed(alpha: Double): Flow<Vec3> = flow {
    var last: Vec3? = null
    collect { r ->
        val v = r.vec()
        val next = last?.let { it + (v - it) * alpha } ?: v
        last = next
        emit(next)
    }
}

/** What the Sensors page shows for one sensor. */
class SensorInfo(val sensor: Sensor) {
    val name: String get() = sensor.name ?: ""
    val vendor: String get() = sensor.vendor ?: ""
    val typeName: String get() = (sensor.stringType ?: "").removePrefix("android.sensor.").replace('_', ' ').ifEmpty { "type ${sensor.type}" }
    val range: Float get() = sensor.maximumRange
    val resolution: Float get() = sensor.resolution
    val powerMilliAmp: Float get() = sensor.power
    val minDelayUs: Int get() = sensor.minDelay
    val wakeUp: Boolean get() = sensor.isWakeUpSensor
    /** Number of values per event for the common types; 1 when unknown. */
    val valueCount: Int get() = when (sensor.type) {
        Sensor.TYPE_LIGHT, Sensor.TYPE_PROXIMITY, Sensor.TYPE_PRESSURE, Sensor.TYPE_AMBIENT_TEMPERATURE, Sensor.TYPE_RELATIVE_HUMIDITY,
        Sensor.TYPE_STEP_COUNTER, Sensor.TYPE_STEP_DETECTOR, Sensor.TYPE_HEART_RATE, Sensor.TYPE_SIGNIFICANT_MOTION -> 1
        Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> 4
        else -> 3
    }
}

/** Heading helpers shared by the compass tool. */
fun HeadingSample.trueHeading(declination: Double?): Double = if (declination == null) magneticDeg else Compass.trueHeading(magneticDeg, declination)

/** Heading with the short-way low-pass applied (see [Compass.smooth]); [alpha] 1 means no smoothing. */
fun Flow<HeadingSample>.smoothedHeading(alpha: Double): Flow<HeadingSample> = flow {
    var last: Double? = null
    collect { s ->
        val v = last?.let { Compass.smooth(it, s.magneticDeg, alpha) } ?: s.magneticDeg
        last = v
        emit(s.copy(magneticDeg = v))
    }
}
