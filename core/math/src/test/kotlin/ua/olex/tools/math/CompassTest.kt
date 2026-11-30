package ua.olex.tools.math

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CompassTest {
    private fun rad(d: Double) = Math.toRadians(d)

    @Test fun wrapKeepsHeadingInZeroTo360() {
        val cases = mapOf(0.0 to 0.0, 360.0 to 0.0, 370.0 to 10.0, -10.0 to 350.0, -370.0 to 350.0, 725.0 to 5.0, 359.9 to 359.9)
        for ((input, expected) in cases) assertEquals("wrap $input", expected, Compass.wrap(input), 1e-9)
    }

    @Test fun differenceIsTheShortWay() {
        val cases = listOf(Triple(10.0, 350.0, 20.0), Triple(350.0, 10.0, -20.0), Triple(90.0, 0.0, 90.0), Triple(180.0, 0.0, -180.0), Triple(0.0, 180.0, -180.0), Triple(5.0, 5.0, 0.0), Triple(359.0, 1.0, -2.0))
        for ((to, from, expected) in cases) assertEquals("$from -> $to", expected, Compass.difference(to, from), 1e-9)
    }

    @Test fun smoothingCrossesNorthWithoutSwinging() {
        assertEquals(0.0, Compass.smooth(350.0, 10.0, 0.5), 1e-9)
        assertEquals(0.0, Compass.smooth(10.0, 350.0, 0.5), 1e-9)
        assertEquals(350.0, Compass.smooth(350.0, 10.0, 0.0), 1e-9)
        assertEquals(10.0, Compass.smooth(350.0, 10.0, 1.0), 1e-9)
        assertEquals(355.0, Compass.smooth(350.0, 10.0, 0.25), 1e-9)
        assertThrows(IllegalArgumentException::class.java) { Compass.smooth(0.0, 0.0, 1.5) }
    }

    @Test fun smoothingConvergesOnAConstantHeading() {
        var h = 200.0
        repeat(60) { h = Compass.smooth(h, 20.0, 0.2) }
        assertEquals(20.0, h, 0.01)
    }

    @Test fun cardinalLettersChangeAtTwentyTwoAndAHalf() {
        val cases = mapOf(0.0 to "N", 22.4 to "N", 22.5 to "NE", 45.0 to "NE", 67.4 to "NE", 67.5 to "E", 90.0 to "E", 135.0 to "SE", 180.0 to "S", 225.0 to "SW", 270.0 to "W", 315.0 to "NW", 337.5 to "N", 359.0 to "N", -45.0 to "NW")
        for ((deg, letter) in cases) assertEquals("cardinal $deg", letter, Compass.cardinal(deg))
    }

    @Test fun trueHeadingAddsDeclinationEastPositive() {
        assertEquals(357.5, Compass.trueHeading(350.0, 7.5), 1e-9)
        assertEquals(2.5, Compass.trueHeading(355.0, 7.5), 1e-9)
        assertEquals(352.5, Compass.trueHeading(0.0, -7.5), 1e-9)
    }

    @Test fun headingFromGravityAndFieldWhenFlat() {
        val g = 9.81
        // North field 20 uT, down 40 uT. Top edge pointing north, east, south, west.
        for ((turn, expected) in mapOf(0.0 to 0.0, 90.0 to 90.0, 180.0 to 180.0, 270.0 to 270.0)) {
            // The phone turned clockwise by [turn]: the world north is at -turn in device axes.
            val mx = -20.0 * sin(rad(turn))
            val my = 20.0 * cos(rad(turn))
            assertEquals("turn $turn", expected, Compass.heading(Vec3(0.0, 0.0, g), Vec3(mx, my, -40.0)), 1e-6)
        }
    }

    @Test fun headingIsTheSameWhenTheTopEdgeIsRaised() {
        val g = 9.81
        val t = rad(30.0)
        val gravity = Vec3(0.0, g * sin(t), g * cos(t))
        // Device y axis = (cos t north, sin t up); device z axis = (-sin t north, cos t up).
        val field = Vec3(0.0, 20.0 * cos(t) - 40.0 * sin(t), -20.0 * sin(t) - 40.0 * cos(t))
        assertEquals(0.0, Compass.heading(gravity, field), 1e-6)
    }

    @Test fun parallelGravityAndFieldAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { Compass.heading(Vec3(0.0, 0.0, 9.81), Vec3(0.0, 0.0, -40.0)) }
    }

    @Test fun circularMeanHandlesTheNorthSeam() {
        assertEquals(0.0, Compass.mean(listOf(350.0, 10.0)).let { Compass.difference(it, 0.0) }, 1e-9)
        assertEquals(90.0, Compass.mean(listOf(90.0, 90.0)), 1e-9)
        assertEquals(355.0, Compass.mean(listOf(350.0, 0.0)), 1e-9)
    }
}
