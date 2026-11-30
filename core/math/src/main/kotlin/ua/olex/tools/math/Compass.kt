package ua.olex.tools.math

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

object Compass {
    /** 0 until 360. */
    fun wrap(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    /** Shortest signed turn from [from] to [to], -180 until 180 (180 maps to -180). */
    fun difference(to: Double, from: Double): Double = wrap(to - from + 180.0) - 180.0

    /**
     * Low-pass that is safe across 359 to 1: moves [previous] toward [next] along the short way by
     * [alpha] (0 none, 1 all).
     */
    fun smooth(previous: Double, next: Double, alpha: Double): Double {
        require(alpha in 0.0..1.0)
        return wrap(previous + alpha * difference(next, previous))
    }

    private val points = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

    /** Eight-point letter for a heading. */
    fun cardinal(deg: Double): String = points[((wrap(deg) + 22.5) / 45.0).toInt() % 8]

    /** Magnetic heading to true heading with the declination (east positive). */
    fun trueHeading(magnetic: Double, declination: Double): Double = wrap(magnetic + declination)

    /**
     * Heading of the phone's top edge (y axis) from gravity and magnetic field samples, 0 = north,
     * 90 = east. Works with the phone held flat or tilted.
     */
    fun heading(gravity: Vec3, magnetic: Vec3): Double {
        val east = magnetic cross gravity
        require(east.length > 0.0) { "Gravity and magnetic field are parallel" }
        val north = gravity cross east
        val e = east.normalized()
        val n = north.normalized()
        return wrap(Math.toDegrees(atan2(e.y, n.y)))
    }

    /** Circular mean, for averaging many headings. */
    fun mean(headings: List<Double>): Double {
        require(headings.isNotEmpty())
        val s = headings.sumOf { sin(Math.toRadians(it)) }
        val c = headings.sumOf { cos(Math.toRadians(it)) }
        return wrap(Math.toDegrees(atan2(s, c)))
    }
}
