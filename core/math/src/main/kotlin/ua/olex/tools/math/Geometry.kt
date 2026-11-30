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

/** What the measure tool measures. */
enum class MeasureMode(val label: String, val minPoints: Int, val maxPoints: Int) {
    /** A chain of segments: each tap adds a point. */
    Distance("Distance", 2, 32),
    /** The floor point first, then the top: the height between them. */
    Height("Height", 2, 2),
    /** A polygon on one surface: the area and the perimeter. */
    Area("Area", 3, 32),
}

data class Segment(val a: Vec3, val b: Vec3) {
    val length: Double get() = Geometry.distance(a, b)
    val midpoint: Vec3 get() = (a + b) * 0.5
}

/**
 * [segments] are what to draw with their lengths; [headline] is the number to show large (the chain
 * length, the height, or the area); [lengthM] is the total length (chain, height or perimeter).
 */
data class Measurement(val mode: MeasureMode, val segments: List<Segment>, val lengthM: Double, val areaM2: Double?, val heightM: Double?, val flat: Boolean) {
    val ready: Boolean get() = segments.isNotEmpty() && (mode != MeasureMode.Area || areaM2 != null)
}

object Measure {
    private val UP = Vec3(0.0, 1.0, 0.0)

    /** Points further than this from the polygon's plane make an area approximate (metres). */
    const val FLAT_TOLERANCE_M = 0.03

    fun of(mode: MeasureMode, points: List<Vec3>): Measurement = when (mode) {
        MeasureMode.Distance -> {
            val segments = points.zipWithNext { a, b -> Segment(a, b) }
            Measurement(mode, segments, segments.sumOf { it.length }, null, null, true)
        }
        MeasureMode.Height -> if (points.size < 2) Measurement(mode, emptyList(), 0.0, null, null, true) else {
            val floor = points[0]; val top = points[1]
            val h = kotlin.math.abs(Geometry.height(top, floor, UP))
            // The line is drawn straight up from the floor level under the top point.
            Measurement(mode, listOf(Segment(Vec3(top.x, floor.y, top.z), top)), h, null, h, true)
        }
        MeasureMode.Area -> if (points.size < 3) {
            val open = points.zipWithNext { a, b -> Segment(a, b) }
            Measurement(mode, open, open.sumOf { it.length }, null, null, true)
        } else {
            val closed = points.indices.map { Segment(points[it], points[(it + 1) % points.size]) }
            Measurement(mode, closed, closed.sumOf { it.length }, Geometry.area(points), null, Geometry.planeDeviation(points) <= FLAT_TOLERANCE_M)
        }
    }
}

/** Largest distance of any vertex from the polygon's mean plane (Newell normal through the centroid), metres. */
fun Geometry.planeDeviation(polygon: List<Vec3>): Double {
    if (polygon.size < 4) return 0.0
    var normal = Vec3.Zero
    for (i in polygon.indices) normal += polygon[i] cross polygon[(i + 1) % polygon.size]
    if (normal.length == 0.0) return 0.0
    val n = normal.normalized()
    val c = polygon.fold(Vec3.Zero) { s, p -> s + p } * (1.0 / polygon.size)
    return polygon.maxOf { kotlin.math.abs((it - c) dot n) }
}

/** Where a world point lands on the screen, from ARCore's column-major view and projection matrices. */
object ScreenProjection {
    /** Pixel coordinates (origin top left), or null when the point is behind the camera or outside the clip volume in depth. */
    fun project(world: Vec3, view: FloatArray, projection: FloatArray, width: Int, height: Int): Pair<Float, Float>? {
        fun mul(m: FloatArray, x: Double, y: Double, z: Double, w: Double) = doubleArrayOf(
            m[0] * x + m[4] * y + m[8] * z + m[12] * w,
            m[1] * x + m[5] * y + m[9] * z + m[13] * w,
            m[2] * x + m[6] * y + m[10] * z + m[14] * w,
            m[3] * x + m[7] * y + m[11] * z + m[15] * w,
        )
        val eye = mul(view, world.x, world.y, world.z, 1.0)
        val clip = mul(projection, eye[0], eye[1], eye[2], eye[3])
        if (clip[3] <= 1e-6) return null
        val ndcZ = clip[2] / clip[3]
        if (ndcZ < -1.0 || ndcZ > 1.0) return null
        val x = (clip[0] / clip[3] * 0.5 + 0.5) * width
        val y = (1.0 - (clip[1] / clip[3] * 0.5 + 0.5)) * height
        return x.toFloat() to y.toFloat()
    }
}
