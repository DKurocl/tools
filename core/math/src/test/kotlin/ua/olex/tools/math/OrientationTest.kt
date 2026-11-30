package ua.olex.tools.math

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OrientationTest {
    private fun rad(d: Double) = Math.toRadians(d)

    /** Rotation vector of a turn about the world up axis; negative is clockwise seen from above. */
    private fun yaw(deg: Double) = Orientation.matrix(0.0, 0.0, sin(rad(deg) / 2), cos(rad(deg) / 2))

    /** Phone stood upright facing the user, back camera pointing at [headingDeg]. */
    private fun upright(headingDeg: Double): DoubleArray {
        // Rotate flat phone 90 degrees about the device x axis, then yaw by -heading.
        val stand = Orientation.matrix(sin(rad(45.0)), 0.0, 0.0, cos(rad(45.0)))
        val turn = yaw(-headingDeg)
        return multiply(turn, stand)
    }

    private fun multiply(a: DoubleArray, b: DoubleArray) = DoubleArray(9) { i ->
        val r = i / 3; val c = i % 3
        (0..2).sumOf { k -> a[r * 3 + k] * b[k * 3 + c] }
    }

    @Test fun identityIsFlatAndFacesNorth() {
        val m = Orientation.matrix(0.0, 0.0, 0.0, 1.0)
        assertTrue(Orientation.isFlat(m))
        assertEquals(0.0, Orientation.heading(m), 1e-9)
    }

    @Test fun flatHeadingFollowsTheTurnClockwise() {
        for (heading in listOf(0.0, 45.0, 90.0, 135.0, 180.0, 270.0, 359.0)) {
            val m = yaw(-heading)
            assertEquals("heading $heading", heading, Orientation.heading(m), 1e-6)
        }
    }

    @Test fun faceDownIsStillFlat() {
        // Phone flipped over about the device y axis: screen down, top edge still the pointer.
        val m = Orientation.matrix(0.0, 1.0, 0.0, 0.0)
        assertTrue(Orientation.isFlat(m))
    }

    @Test fun uprightHeadingIsWhereTheBackPoints() {
        for (heading in listOf(0.0, 90.0, 180.0, 270.0, 33.0)) {
            val m = upright(heading)
            assertFalse(Orientation.isFlat(m))
            assertEquals("heading $heading", heading, Orientation.heading(m), 1e-6)
        }
    }

    @Test fun matrixIsNormalisedAndRejectsZero() {
        val a = Orientation.matrix(0.0, 0.0, 0.5, 0.5)
        val b = Orientation.matrix(0.0, 0.0, 2.0, 2.0)
        for (i in 0 until 9) assertEquals(a[i], b[i], 1e-12)
        assertThrows(IllegalArgumentException::class.java) { Orientation.matrix(0.0, 0.0, 0.0, 0.0) }
    }
}
