package ua.olex.tools.math

import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeometryTest {
    private fun v(x: Double, y: Double, z: Double) = Vec3(x, y, z)

    @Test fun distanceAndChain() {
        assertEquals(5.0, Geometry.distance(v(0.0, 0.0, 0.0), v(3.0, 4.0, 0.0)), 1e-9)
        assertEquals(3.0, Geometry.chain(listOf(v(0.0, 0.0, 0.0), v(1.0, 0.0, 0.0), v(1.0, 2.0, 0.0))), 1e-9)
        assertEquals(0.0, Geometry.chain(listOf(v(1.0, 1.0, 1.0))), 0.0)
    }

    @Test fun heightAboveTheFloor() {
        val floor = v(0.0, 0.0, 0.0)
        val up = v(0.0, 1.0, 0.0)
        assertEquals(1.7, Geometry.height(v(5.0, 1.7, 2.0), floor, up), 1e-9)
        // The normal does not have to be a unit vector.
        assertEquals(1.7, Geometry.height(v(5.0, 1.7, 2.0), floor, v(0.0, 4.0, 0.0)), 1e-9)
        assertEquals(-0.3, Geometry.height(v(0.0, -0.3, 0.0), floor, up), 1e-9)
    }

    @Test fun areaOfPolygons() {
        val square = listOf(v(0.0, 0.0, 0.0), v(1.0, 0.0, 0.0), v(1.0, 0.0, 1.0), v(0.0, 0.0, 1.0))
        assertEquals(1.0, Geometry.area(square), 1e-9)
        assertEquals(1.0, Geometry.area(square.reversed()), 1e-9)
        val triangle = listOf(v(0.0, 0.0, 0.0), v(3.0, 0.0, 0.0), v(0.0, 4.0, 0.0))
        assertEquals(6.0, Geometry.area(triangle), 1e-9)
        val room = listOf(v(0.0, 0.0, 0.0), v(4.0, 0.0, 0.0), v(4.0, 0.0, 3.0), v(2.0, 0.0, 3.0), v(2.0, 0.0, 5.0), v(0.0, 0.0, 5.0))
        assertEquals(4.0 * 3.0 + 2.0 * 2.0 + 0.0, Geometry.area(room) - 0.0, 1e-9)
    }

    @Test fun areaOfATiltedPlaneIsTheTrueArea() {
        val s = 1 / sqrt(2.0)
        val tilted = listOf(v(0.0, 0.0, 0.0), v(1.0, 0.0, 0.0), v(1.0, s, s), v(0.0, s, s))
        assertEquals(1.0, Geometry.area(tilted), 1e-9)
    }

    @Test fun degeneratePolygons() {
        assertEquals(0.0, Geometry.area(listOf(v(0.0, 0.0, 0.0), v(1.0, 0.0, 0.0), v(2.0, 0.0, 0.0))), 1e-9)
        assertThrows(IllegalArgumentException::class.java) { Geometry.area(listOf(v(0.0, 0.0, 0.0), v(1.0, 0.0, 0.0))) }
    }

    @Test fun planeDistanceAndProjection() {
        val origin = v(0.0, 0.0, 0.0)
        val up = v(0.0, 2.0, 0.0)
        assertEquals(3.0, Geometry.planeDistance(v(1.0, -3.0, 4.0), origin, up), 1e-9)
        assertEquals(v(1.0, 0.0, 4.0), Geometry.project(v(1.0, 3.0, 4.0), origin, up))
    }

    @Test fun lengthsInCentimetresMetresAndInches() {
        val cases = listOf(
            Triple(0.034, false, "3.4 cm"), Triple(0.995, false, "99.5 cm"), Triple(1.234, false, "1.23 m"),
            Triple(0.0254 * 5, true, "5.0 in"), Triple(1.0, true, "3 ft 3 in"), Triple(0.0, false, "0.0 cm"),
        )
        for ((metres, imperial, text) in cases) assertEquals("$metres $imperial", text, Units.length(metres, imperial))
    }

    @Test fun areasInSquareMetresAndFeet() {
        assertEquals("2.50 m²", Units.area(2.5, false))
        assertEquals("10.8 sq ft", Units.area(1.0, true))
    }
}
