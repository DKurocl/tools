package ua.olex.tools.math

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelTest {
    private val g = 9.81
    private fun rad(d: Double) = Math.toRadians(d)

    @Test fun flatPhoneReadsZero() {
        val t = Level.flat(Vec3(0.0, 0.0, g))
        assertEquals(0.0, t.rollDeg, 1e-9)
        assertEquals(0.0, t.pitchDeg, 1e-9)
        assertEquals(0.0, t.totalDeg, 1e-9)
    }

    @Test fun flatTiltFollowsTheEdges() {
        // (roll tilt, pitch tilt) in degrees -> gravity in device axes.
        val cases = listOf(10.0 to 0.0, -10.0 to 0.0, 0.0 to 5.0, 0.0 to -20.0)
        for ((roll, pitch) in cases) {
            val t = Level.flat(Vec3(g * sin(rad(roll)), g * sin(rad(pitch)), g * cos(rad(roll)) * cos(rad(pitch))))
            assertEquals("roll for $roll/$pitch", roll, t.rollDeg, 0.6)
            assertEquals("pitch for $roll/$pitch", pitch, t.pitchDeg, 0.6)
        }
    }

    @Test fun faceUpAndFaceDownAnglesFromFlat() {
        assertEquals(0.0, Level.fromFlat(Vec3(0.0, 0.0, g)), 1e-9)
        assertEquals(180.0, Level.fromFlat(Vec3(0.0, 0.0, -g)), 1e-9)
        assertEquals(90.0, Level.fromFlat(Vec3(0.0, g, 0.0)), 1e-9)
        assertEquals(30.0, Level.fromFlat(Vec3(0.0, g * sin(rad(30.0)), g * cos(rad(30.0)))), 1e-9)
    }

    @Test fun edgeAngleIsTheNearestEdgeFromHorizontalInAnyOrientation() {
        // The phone turned clockwise by t from upright: gravity is (-sin t, cos t) in the screen plane.
        val cases = mapOf(
            0.0 to 0.0, 30.0 to 30.0, -30.0 to -30.0, 10.0 to 10.0, 44.0 to 44.0, 46.0 to -44.0,
            90.0 to 0.0, 100.0 to 10.0, -100.0 to -10.0, 180.0 to 0.0, 175.0 to -5.0, 270.0 to 0.0,
        )
        for ((turn, expected) in cases) {
            val v = Vec3(-g * sin(rad(turn)), g * cos(rad(turn)), 0.0)
            assertEquals("turn $turn", expected, Level.onEdge(v), 1e-9)
        }
    }

    @Test fun levelIsWithinTolerance() {
        assertTrue(Level.isLevel(0.0))
        assertTrue(Level.isLevel(-0.1))
        assertFalse(Level.isLevel(0.11))
        assertTrue(Level.isLevel(0.5, 0.5))
    }

    @Test fun calibrationOnAKnownFlatSurfaceZeroesThatReading() {
        val onTable = Level.flat(Vec3(g * sin(rad(0.4)), -g * sin(rad(0.3)), g))
        val calibration = LevelCalibration.from(onTable)
        val again = calibration.apply(onTable)
        assertEquals(0.0, again.rollDeg, 1e-9)
        assertEquals(0.0, again.pitchDeg, 1e-9)
        val tilted = calibration.apply(Level.flat(Vec3(g * sin(rad(5.4)), -g * sin(rad(0.3)), g * cos(rad(5.4)))))
        assertEquals(5.0, tilted.rollDeg, 0.1)
    }

    @Test fun noGravityIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { Level.flat(Vec3.Zero) }
        assertThrows(IllegalArgumentException::class.java) { Level.onEdge(Vec3.Zero) }
        assertThrows(IllegalArgumentException::class.java) { Inclinometer.edge(Vec3.Zero) }
    }

    @Test fun inclinometerReadsTheLongEdge() {
        assertEquals(0.0, Inclinometer.edge(Vec3(0.0, 0.0, g)), 1e-9)
        assertEquals(90.0, Inclinometer.edge(Vec3(0.0, g, 0.0)), 1e-9)
        assertEquals(-90.0, Inclinometer.edge(Vec3(0.0, -g, 0.0)), 1e-9)
        assertEquals(30.0, Inclinometer.edge(Vec3(0.0, g * sin(rad(30.0)), g * cos(rad(30.0)))), 1e-9)
    }

    @Test fun relativeAngleWrapsAroundTheZero() {
        assertEquals(-4.0, Inclinometer.relative(358.0, 2.0), 1e-9)
        assertEquals(15.0, Inclinometer.relative(45.0, 30.0), 1e-9)
        assertEquals(-15.0, Inclinometer.relative(30.0, 45.0), 1e-9)
    }
}
