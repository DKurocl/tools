package ua.olex.tools.math

import kotlin.math.abs
import kotlin.math.roundToInt

/** Geometry for the measure tool, in metres in the AR world frame. */
object Geometry {
    fun distance(a: Vec3, b: Vec3) = (a - b).length

    /** Length of a chain of segments through [points]. */
    fun chain(points: List<Vec3>): Double = points.zipWithNext().sumOf { (a, b) -> distance(a, b) }

    /** Height of [point] above a floor plane given by any floor point and its upward normal. */
    fun height(point: Vec3, floorPoint: Vec3, floorNormal: Vec3): Double =
        (point - floorPoint) dot floorNormal.normalized()

    /** Area of a planar polygon in 3D (vertices in order, either winding), square metres. */
    fun area(polygon: List<Vec3>): Double {
        require(polygon.size >= 3) { "A polygon needs three points" }
        var sum = Vec3.Zero
        for (i in polygon.indices) sum += polygon[i] cross polygon[(i + 1) % polygon.size]
        return 0.5 * sum.length
    }

    /** Distance of [point] from the plane through [planePoint] with [normal]. */
    fun planeDistance(point: Vec3, planePoint: Vec3, normal: Vec3): Double =
        abs((point - planePoint) dot normal.normalized())

    /** The point projected onto that plane, for snapping taps to a surface. */
    fun project(point: Vec3, planePoint: Vec3, normal: Vec3): Vec3 {
        val n = normal.normalized()
        return point - n * ((point - planePoint) dot n)
    }
}

/** Display of lengths in centimetres or inches. */
object Units {
    private const val INCH = 0.0254

    fun length(metres: Double, imperial: Boolean): String {
        if (imperial) {
            val inches = metres / INCH
            if (inches < 12.0) return "%.1f in".format(java.util.Locale.US, inches)
            val total = inches.roundToInt()
            return "${total / 12} ft ${total % 12} in"
        }
        val cm = metres * 100.0
        return if (cm < 100.0) "%.1f cm".format(java.util.Locale.US, cm) else "%.2f m".format(java.util.Locale.US, metres)
    }

    fun area(squareMetres: Double, imperial: Boolean): String =
        if (imperial) "%.1f sq ft".format(java.util.Locale.US, squareMetres / (INCH * 12) / (INCH * 12))
        else "%.2f m²".format(java.util.Locale.US, squareMetres)
}
