package ua.olex.tools.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TorchTest {
    @Test fun aTorchThatCannotDimHasOneStep() {
        val l = TorchLevels(1)
        assertEquals(1, l.steps)
        for (p in listOf(0.0, 0.5, 1.0)) assertEquals(1, l.levelFor(p))
        assertEquals(1.0, l.positionFor(1), 0.0)
    }

    @Test fun sliderPositionsMapToTheDevicesRealLevels() {
        val l = TorchLevels(5)
        val cases = mapOf(0.0 to 1, 0.24 to 2, 0.25 to 2, 0.5 to 3, 0.76 to 4, 1.0 to 5, -1.0 to 1, 2.0 to 5)
        for ((position, level) in cases) assertEquals("position $position", level, l.levelFor(position))
    }

    @Test fun levelsRoundTripThroughThePosition() {
        for (max in listOf(2, 5, 10, 100)) {
            val l = TorchLevels(max)
            for (level in 1..max) assertEquals("max $max level $level", level, l.levelFor(l.positionFor(level)))
        }
    }

    @Test fun everyLevelIsReachable() {
        val l = TorchLevels(7)
        val reached = (0..1000).map { l.levelFor(it / 1000.0) }.toSet()
        assertEquals((1..7).toSet(), reached)
    }

    @Test fun zeroLevelsIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { TorchLevels(0) }
    }

    @Test fun sosIsThreeShortThreeLongThreeShort() {
        val p = Sos.pattern(100)
        val onDurations = p.filter { it.first }.map { it.second }
        assertEquals(listOf(100L, 100, 100, 300, 300, 300, 100, 100, 100), onDurations)
        // 27 units for the letters and their gaps, then 7 units before it repeats.
        assertEquals(3400L, p.sumOf { it.second })
        assertEquals(false, p.last().first)
        // On and off strictly alternate except around the long gaps.
        assertEquals(true, p.first().first)
    }
}
