package ua.olex.tools.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LightMetalTest {
    @Test fun luxStatsTrackCurrentAverageAndMax() {
        val s = LuxStats()
        assertTrue(s.average.isNaN())
        listOf(100.0, 300.0, 200.0).forEach(s::add)
        assertEquals(200.0, s.current, 0.0)
        assertEquals(200.0, s.average, 1e-9)
        assertEquals(300.0, s.max, 0.0)
        s.reset()
        assertTrue(s.current.isNaN())
        assertEquals(Double.NEGATIVE_INFINITY, s.max, 0.0)
    }

    @Test fun negativeLuxIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { LuxStats().add(-1.0) }
    }

    @Test fun referenceIsTheClosestAtOrBelow() {
        assertNull(LuxReference.nearestBelow(0.5))
        assertEquals("Moonlight", LuxReference.nearestBelow(1.0)?.first)
        assertEquals("Office", LuxReference.nearestBelow(600.0)?.first)
        assertEquals("Daylight", LuxReference.nearestBelow(10_000.0)?.first)
        assertEquals("Direct sun", LuxReference.nearestBelow(250_000.0)?.first)
    }

    @Test fun metalWaitsForItsBaseline() {
        val d = MetalDetector(baselineSamples = 20)
        repeat(20) {
            assertFalse(d.isReady && it < 19)
            assertNull(d.add(Vec3(0.0, 0.0, 50.0)))
        }
        assertTrue(d.isReady)
        assertEquals(50.0, d.baseline, 1e-9)
    }

    @Test fun metalLevelAndToneRiseWithTheDifference() {
        val d = MetalDetector(baselineSamples = 5)
        repeat(5) { d.add(Vec3(30.0, 0.0, 40.0)) }
        val none = d.add(Vec3(30.0, 0.0, 40.0))!!
        assertEquals(0.0, none.delta, 1e-9)
        assertEquals(200.0, none.toneHz, 1e-9)
        val half = d.add(Vec3(0.0, 0.0, 80.0))!!
        assertEquals(30.0, half.delta, 1e-9)
        assertEquals(0.5, half.level, 1e-9)
        assertEquals(1100.0, half.toneHz, 1e-9)
        val dropped = d.add(Vec3(0.0, 0.0, 20.0))!!
        assertEquals(-30.0, dropped.delta, 1e-9)
        assertEquals(0.5, dropped.level, 1e-9)
        val saturated = d.add(Vec3(0.0, 0.0, 500.0))!!
        assertEquals(1.0, saturated.level, 1e-9)
        assertEquals(2000.0, saturated.toneHz, 1e-9)
    }

    @Test fun metalResetStartsTheBaselineAgain() {
        val d = MetalDetector(baselineSamples = 2)
        repeat(2) { d.add(Vec3(0.0, 0.0, 50.0)) }
        d.reset()
        assertTrue(d.baseline.isNaN())
        assertNull(d.add(Vec3(0.0, 0.0, 70.0)))
        assertNull(d.add(Vec3(0.0, 0.0, 70.0)))
        assertEquals(70.0, d.baseline, 1e-9)
        assertNotNull(d.add(Vec3(0.0, 0.0, 70.0)))
    }

    @Test fun metalProgressCountsTheBaselineSamples() {
        val d = MetalDetector(baselineSamples = 4)
        assertEquals(0.0, d.progress, 0.0)
        d.add(Vec3(0.0, 0.0, 50.0)); d.add(Vec3(0.0, 0.0, 50.0))
        assertEquals(0.5, d.progress, 1e-9)
        d.add(Vec3(0.0, 0.0, 50.0)); d.add(Vec3(0.0, 0.0, 50.0)); d.add(Vec3(0.0, 0.0, 50.0))
        assertEquals(1.0, d.progress, 0.0)
    }
}
