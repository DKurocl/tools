package ua.olex.tools.math

import kotlin.math.log10
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundSessionTest {
    @Test fun keepsCurrentMaxAndEnergyAverage() {
        val s = SoundSession()
        s.add(60.0); s.add(60.0); s.add(70.0)
        assertEquals(70.0, s.current, 0.0)
        assertEquals(70.0, s.max, 0.0)
        assertEquals(10 * log10((1e6 + 1e6 + 1e7) / 3), s.average, 1e-9)
    }

    @Test fun graphGetsOneValueEveryEightWindowsAsTheirEnergyMean() {
        val s = SoundSession()
        repeat(7) { s.add(50.0) }
        assertTrue(s.graph.isEmpty())
        s.add(50.0)
        assertEquals(listOf(50.0), s.graph.map { Math.round(it * 1e6) / 1e6 })
        // A second with one loud window is dominated by it: mean energy, not mean dB.
        repeat(7) { s.add(40.0) }
        s.add(80.0)
        assertEquals(10 * log10((7 * 1e4 + 1e8) / 8), s.graph.last(), 1e-9)
    }

    @Test fun graphKeepsTheLastSixtySeconds() {
        val s = SoundSession()
        repeat(8 * 90) { s.add(it / 8.0) }
        assertEquals(60, s.graph.size)
        assertTrue(s.graph.first() < s.graph.last())
    }

    @Test fun resetStartsOver() {
        val s = SoundSession()
        repeat(16) { s.add(55.0) }
        s.reset()
        assertTrue(s.current.isNaN() && s.average.isNaN() && s.graph.isEmpty())
        assertEquals(Double.NEGATIVE_INFINITY, s.max, 0.0)
    }
}

class MagnifierFilterTest {
    @Test fun normalChangesNothing() {
        assertEquals(Triple(12, 200, 99), MagnifierFilter.Normal.apply(12, 200, 99))
    }

    @Test fun invertedFlipsEveryChannel() {
        assertEquals(Triple(255, 255, 255), MagnifierFilter.Inverted.apply(0, 0, 0))
        assertEquals(Triple(0, 0, 0), MagnifierFilter.Inverted.apply(255, 255, 255))
        assertEquals(Triple(245, 155, 55), MagnifierFilter.Inverted.apply(10, 100, 200))
    }

    @Test fun highContrastPushesDarkDarkerAndLightLighter() {
        val grey = MagnifierFilter.HighContrast.apply(128, 128, 128)
        assertTrue("mid grey stays near mid, got $grey", grey.first in 120..135)
        val dark = MagnifierFilter.HighContrast.apply(70, 70, 70)
        val light = MagnifierFilter.HighContrast.apply(190, 190, 190)
        assertTrue(dark.first < 70 && light.first > 190)
        // Output is grey: the three channels agree.
        val c = MagnifierFilter.HighContrast.apply(200, 40, 90)
        assertEquals(c.first, c.second); assertEquals(c.second, c.third)
        assertEquals(Triple(0, 0, 0), MagnifierFilter.HighContrast.apply(0, 0, 0))
        assertEquals(Triple(255, 255, 255), MagnifierFilter.HighContrast.apply(255, 255, 255))
    }

    @Test fun everyMatrixIsFourByFive() {
        for (f in MagnifierFilter.entries) assertEquals(20, f.matrix().size)
    }
}
