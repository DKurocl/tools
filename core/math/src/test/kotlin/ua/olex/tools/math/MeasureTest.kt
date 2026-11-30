package ua.olex.tools.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasureTest {
    private fun v(x: Double, y: Double, z: Double) = Vec3(x, y, z)

    @Test fun distanceIsTheChainThroughEveryPoint() {
        val m = Measure.of(MeasureMode.Distance, listOf(v(0.0, 0.0, 0.0), v(1.0, 0.0, 0.0), v(1.0, 0.0, 2.0)))
        assertEquals(2, m.segments.size)
        assertEquals(3.0, m.lengthM, 1e-9)
        assertEquals(listOf(1.0, 2.0), m.segments.map { it.length })
        assertTrue(m.ready)
    }

    @Test fun oneOrNoPointsIsNotAMeasurementYet() {
        assertFalse(Measure.of(MeasureMode.Distance, emptyList()).ready)
        assertFalse(Measure.of(MeasureMode.Distance, listOf(v(1.0, 2.0, 3.0))).ready)
        assertFalse(Measure.of(MeasureMode.Height, listOf(v(1.0, 2.0, 3.0))).ready)
    }

    @Test fun heightIsVerticalWhateverTheSidewaysOffset() {
        // Floor point, then a top point 1.8 m up and 0.4 m to the side: still 1.8 m.
        val m = Measure.of(MeasureMode.Height, listOf(v(2.0, -1.0, 3.0), v(2.4, 0.8, 3.0)))
        assertEquals(1.8, m.heightM!!, 1e-9)
        assertEquals(1.8, m.lengthM, 1e-9)
        // The drawn line is the vertical one from the floor level under the top point.
        assertEquals(v(2.4, -1.0, 3.0), m.segments.single().a)
        assertEquals(v(2.4, 0.8, 3.0), m.segments.single().b)
        assertEquals(1.8, m.segments.single().length, 1e-9)
    }

    @Test fun heightIsPositiveEvenWhenTheTopIsTappedFirstBelow() {
        assertEquals(0.5, Measure.of(MeasureMode.Height, listOf(v(0.0, 1.0, 0.0), v(0.0, 0.5, 0.0))).heightM!!, 1e-9)
    }

    @Test fun areaClosesThePolygonAndGivesTheArea() {
        val room = listOf(v(0.0, 0.0, 0.0), v(4.0, 0.0, 0.0), v(4.0, 0.0, 3.0), v(0.0, 0.0, 3.0))
        val m = Measure.of(MeasureMode.Area, room)
        assertEquals(4, m.segments.size)
        assertEquals(12.0, m.areaM2!!, 1e-9)
        assertEquals(14.0, m.lengthM, 1e-9)
        assertTrue(m.flat)
        assertEquals(v(0.0, 0.0, 3.0), m.segments.last().a)
        assertEquals(v(0.0, 0.0, 0.0), m.segments.last().b)
    }

    @Test fun areaNeedsThreePoints() {
        val m = Measure.of(MeasureMode.Area, listOf(v(0.0, 0.0, 0.0), v(1.0, 0.0, 0.0)))
        assertNull(m.areaM2)
        assertFalse(m.ready)
        assertEquals(1.0, m.lengthM, 1e-9)
    }

    @Test fun pointsOffOneSurfaceAreFlaggedNotFlat() {
        val warped = listOf(v(0.0, 0.0, 0.0), v(1.0, 0.0, 0.0), v(1.0, 0.0, 1.0), v(0.0, 0.2, 1.0))
        val m = Measure.of(MeasureMode.Area, warped)
        assertNotNull(m.areaM2)
        assertFalse("0.2 m off the plane is not flat", m.flat)
        val tilted = listOf(v(0.0, 0.0, 0.0), v(1.0, 0.5, 0.0), v(1.0, 0.5, 1.0), v(0.0, 0.0, 1.0))
        assertTrue("a tilted but flat polygon is flat", Measure.of(MeasureMode.Area, tilted).flat)
    }

    @Test fun planeDeviationOfAFlatPolygonIsZero() {
        assertEquals(0.0, Geometry.planeDeviation(listOf(v(0.0, 0.0, 0.0), v(1.0, 0.0, 0.0), v(1.0, 0.0, 1.0), v(0.0, 0.0, 1.0))), 1e-12)
        assertEquals(0.0, Geometry.planeDeviation(listOf(v(0.0, 0.0, 0.0), v(1.0, 1.0, 1.0), v(2.0, 0.0, 5.0))), 0.0)
    }

    @Test fun modePointLimitsAreSane() {
        for (m in MeasureMode.entries) assertTrue(m.minPoints in 2..m.maxPoints)
    }
}

class ScreenProjectionTest {
    // Right-handed OpenGL camera at the origin looking down -z, 90 degree vertical field, square aspect.
    private val identity = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
    private fun perspective(near: Float = 0.1f, far: Float = 100f) = FloatArray(16).also {
        it[0] = 1f; it[5] = 1f; it[10] = -(far + near) / (far - near); it[11] = -1f; it[14] = -2f * far * near / (far - near)
    }

    @Test fun aPointStraightAheadIsInTheMiddle() {
        val p = ScreenProjection.project(Vec3(0.0, 0.0, -2.0), identity, perspective(), 1000, 500)!!
        assertEquals(500f, p.first, 0.01f)
        assertEquals(250f, p.second, 0.01f)
    }

    @Test fun rightAndUpMoveRightAndUp() {
        val p = ScreenProjection.project(Vec3(1.0, 1.0, -2.0), identity, perspective(), 1000, 500)!!
        assertEquals(750f, p.first, 0.01f)   // ndc x = 0.5
        assertEquals(125f, p.second, 0.01f)  // ndc y = 0.5, screen y grows downward
    }

    @Test fun pointsBehindTheCameraOrTooFarAreHidden() {
        assertNull(ScreenProjection.project(Vec3(0.0, 0.0, 2.0), identity, perspective(), 1000, 500))
        assertNull(ScreenProjection.project(Vec3(0.0, 0.0, -500.0), identity, perspective(), 1000, 500))
        assertNull(ScreenProjection.project(Vec3(0.0, 0.0, -0.01), identity, perspective(), 1000, 500))
    }

    @Test fun theViewMatrixMovesTheWorld() {
        // Camera moved 1 m to the right: the view matrix translates the world by -1 in x.
        val view = identity.copyOf().also { it[12] = -1f }
        val p = ScreenProjection.project(Vec3(1.0, 0.0, -2.0), view, perspective(), 1000, 500)!!
        assertEquals(500f, p.first, 0.01f)
    }
}
