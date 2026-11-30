package ua.olex.tools.math

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Tilt of the phone from a gravity sample (device axes, any unit). x points right, y up the screen,
 * z out of the screen. All angles are degrees.
 */
data class Tilt(val rollDeg: Double, val pitchDeg: Double) {
    /** Total angle from perfectly flat. */
    val totalDeg: Double get() = hypot(rollDeg, pitchDeg)
}

object Level {
    /** Phone lying flat: how far the right edge and the top edge are down from horizontal. */
    fun flat(gravity: Vec3): Tilt {
        require(gravity.length > 0.0) { "No gravity" }
        return Tilt(Math.toDegrees(atan2(gravity.x, gravity.z)), Math.toDegrees(atan2(gravity.y, gravity.z)))
    }

    /** Angle between the screen normal and straight up, 0 when flat face up, 180 face down. */
    fun fromFlat(gravity: Vec3): Double =
        Math.toDegrees(acos((gravity.z / gravity.length).coerceIn(-1.0, 1.0)))

    /**
     * Phone standing on an edge (screen facing you): angle of the top edge from horizontal in the
     * screen plane, -90..90, 0 when the long edge is level.
     */
    fun onEdge(gravity: Vec3): Double {
        require(gravity.length > 0.0) { "No gravity" }
        val a = Math.toDegrees(atan2(gravity.x, gravity.y))
        return when {
            a > 90 -> a - 180
            a < -90 -> a + 180
            else -> a
        }
    }

    /** True when the reading is within [toleranceDeg] of zero: the moment of the haptic tick. */
    fun isLevel(deg: Double, toleranceDeg: Double = 0.1) = abs(deg) <= toleranceDeg
}

/** Calibration against a surface the owner knows is flat: the stored offset is subtracted. */
data class LevelCalibration(val rollOffset: Double = 0.0, val pitchOffset: Double = 0.0) {
    fun apply(t: Tilt) = Tilt(t.rollDeg - rollOffset, t.pitchDeg - pitchOffset)

    companion object {
        /** The reading taken on the flat surface becomes the new zero. */
        fun from(reading: Tilt) = LevelCalibration(reading.rollDeg, reading.pitchDeg)
    }
}

/** Inclinometer: the angle of the phone's long edge from horizontal, with a relative zero. */
object Inclinometer {
    /** Edge up the screen: 0 when the long edge is level, 90 when standing upright. */
    fun edge(gravity: Vec3): Double {
        require(gravity.length > 0.0) { "No gravity" }
        return Math.toDegrees(asin((gravity.y / gravity.length).coerceIn(-1.0, 1.0)))
    }

    /** Difference from a set zero, wrapped to -180..180. */
    fun relative(current: Double, zero: Double): Double = Compass.difference(current, zero)
}
