package ua.olex.tools.math

import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundTest {
    private fun sine(hz: Double, amplitude: Double, fs: Int = 48_000, seconds: Double = 1.0) =
        FloatArray((fs * seconds).toInt()) { (amplitude * sin(2 * PI * hz * it / fs)).toFloat() }

    @Test fun decibelsFromKnownSineAmplitudes() {
        // rms of a sine is A / sqrt(2): 20 log10(A) - 3.0103 dBFS.
        val cases = mapOf(1.0 to -3.01, 0.5 to -9.03, 0.1 to -23.01, 0.01 to -43.01)
        for ((amplitude, expected) in cases) {
            assertEquals("amplitude $amplitude", expected, Decibels.dbfs(sine(1000.0, amplitude)), 0.01)
        }
    }

    @Test fun silenceIsAFiniteFloor() {
        assertEquals(-240.0, Decibels.dbfs(FloatArray(100)), 1e-9)
    }

    @Test fun shortsAreScaledToFullScale() {
        val pcm = ShortArray(48_000) { (16384 * sin(2 * PI * 1000.0 * it / 48_000)).toInt().toShort() }
        assertEquals(-9.03, Decibels.dbfs(Decibels.fromShorts(pcm)), 0.02)
    }

    @Test fun approximateLevelAddsTheOwnersOffset() {
        assertEquals(60.0, Decibels.approximate(-30.0, 90.0), 1e-9)
    }

    @Test fun aWeightingMatchesIecReferenceValues() {
        // IEC 61672-1 A-weighting at standard third-octave frequencies, tolerance 0.5 dB.
        val reference = mapOf(
            31.5 to -39.4, 63.0 to -26.2, 125.0 to -16.1, 250.0 to -8.6, 500.0 to -3.2, 1000.0 to 0.0,
            2000.0 to 1.2, 4000.0 to 1.0, 8000.0 to -1.1,
        )
        // Tolerance 0.5 dB up to 4 kHz at 44.1 kHz and up to 6.3 kHz at 48 kHz (see AWeighting).
        for ((rate, top) in mapOf(44_100.0 to 4000.0, 48_000.0 to 4000.0)) {
            val filter = AWeighting(rate)
            for ((hz, db) in reference.filterKeys { it <= top }) assertEquals("$hz Hz at $rate", db, filter.responseDb(hz), 0.5)
        }
        // The known limit above that: the 8 kHz error is documented, so a regression shows up.
        assertEquals(-1.1, AWeighting(48_000.0).responseDb(8000.0), 0.7)
    }

    @Test fun aWeightingThirdOctaveSweepStaysWithinTolerance() {
        val reference = mapOf(
            40.0 to -34.6, 50.0 to -30.2, 80.0 to -22.5, 100.0 to -19.1, 160.0 to -13.4, 200.0 to -10.9,
            315.0 to -6.6, 400.0 to -4.8, 630.0 to -1.9, 800.0 to -0.8, 1250.0 to 0.6, 1600.0 to 1.0,
            2500.0 to 1.3, 3150.0 to 1.2, 5000.0 to 0.5, 6300.0 to -0.1,
        )
        val filter = AWeighting(48_000.0)
        for ((hz, db) in reference) assertEquals("$hz Hz", db, filter.responseDb(hz), 0.5)
    }

    @Test fun filteringASineChangesItsLevelByTheWeighting() {
        val filter = AWeighting(48_000.0)
        val cases = mapOf(1000.0 to 0.0, 100.0 to -19.1, 4000.0 to 1.0)
        for ((hz, expected) in cases) {
            filter.reset()
            val out = filter.filter(sine(hz, 0.5))
            // Skip the first half second: the filter has to settle.
            val settled = Decibels.dbfs(out, 24_000, out.size)
            val input = Decibels.dbfs(sine(hz, 0.5), 24_000, 48_000)
            assertEquals("$hz Hz", expected, settled - input, 0.5)
        }
    }

    @Test fun statsKeepCurrentMaxAndEnergyAverage() {
        val s = SoundStats()
        s.add(60.0)
        s.add(60.0)
        assertEquals(60.0, s.average, 1e-9)
        s.add(70.0)
        assertEquals(70.0, s.max, 1e-9)
        assertEquals(70.0, s.current, 1e-9)
        // Leq of 60, 60, 70 is 10 log10((1e6 + 1e6 + 1e7) / 3).
        assertEquals(10 * log10((1e6 + 1e6 + 1e7) / 3), s.average, 1e-9)
    }

    @Test fun graphKeepsTheLastSixtySeconds() {
        val s = SoundStats()
        for (i in 1..100) s.add(i.toDouble())
        assertEquals(60, s.graph.size)
        assertEquals(41.0, s.graph.first(), 0.0)
        assertEquals(100.0, s.graph.last(), 0.0)
        assertTrue(s.max == 100.0)
    }

    @Test fun emptyStatsAreNotNumbers() {
        val s = SoundStats()
        assertTrue(s.average.isNaN())
        assertTrue(s.current.isNaN())
    }
}

class ToneGeneratorTest {
    @Test fun frequencyMatchesByZeroCrossings() {
        val rate = 22_050
        for (hz in listOf(200.0, 1000.0, 2000.0)) {
            val buffer = ShortArray(rate)
            ToneGenerator(rate).fill(buffer, hz, 0.5)
            var crossings = 0
            for (i in 1 until buffer.size) if (buffer[i - 1] < 0 && buffer[i] >= 0) crossings++
            assertEquals("$hz Hz", hz, crossings.toDouble(), 2.0)
        }
    }

    @Test fun amplitudeIsRespected() {
        val buffer = ShortArray(22_050)
        ToneGenerator(22_050).fill(buffer, 440.0, 0.25)
        assertEquals(0.25 * Short.MAX_VALUE, buffer.maxOf { it }.toDouble(), 40.0)
    }

    @Test fun pitchChangesWithoutAClick() {
        val gen = ToneGenerator(22_050)
        val a = ShortArray(441)
        val b = ShortArray(441)
        gen.fill(a, 300.0, 0.5)
        gen.fill(b, 1800.0, 0.5)
        // The largest sample-to-sample step at 1800 Hz is 2 pi f / rate * amplitude; the join must not exceed it.
        val limit = 2 * PI * 1800.0 / 22_050 * 0.5 * Short.MAX_VALUE * 1.05
        assertTrue(kotlin.math.abs(b[0] - a.last()).toDouble() <= limit)
    }
}

class SoundMeterTest {
    private fun pcm(hz: Double, amplitude: Double, seconds: Double = 1.0, rate: Int = 48_000) =
        ShortArray((rate * seconds).toInt()) { (amplitude * Short.MAX_VALUE * sin(2 * PI * hz * it / rate)).toInt().toShort() }

    private fun run(meter: SoundMeter, samples: ShortArray, chunk: Int): List<Double> {
        val out = mutableListOf<Double>()
        var i = 0
        while (i < samples.size) { val n = minOf(chunk, samples.size - i); out += meter.add(samples.copyOfRange(i, i + n)); i += n }
        return out
    }

    @Test fun oneSecondGivesEightWindowsWhateverTheBlockSize() {
        for (chunk in listOf(441, 4800, 1000, 48_000)) {
            val levels = run(SoundMeter(), pcm(1000.0, 0.1), chunk)
            assertEquals("chunk $chunk", 8, levels.size)
        }
    }

    @Test fun aThousandHertzSineReadsItsDbfsPlusTheOffset() {
        // 1 kHz is the A-weighting's reference: amplitude 0.1 is -23.01 dBFS.
        val levels = run(SoundMeter(offsetDb = 90.0), pcm(1000.0, 0.1), 4800)
        for (level in levels.drop(2)) assertEquals(66.99, level, 0.15)
    }

    @Test fun lowFrequenciesAreWeightedDown() {
        val flat = run(SoundMeter(offsetDb = 0.0), pcm(1000.0, 0.5), 4800).drop(2).average()
        val low = run(SoundMeter(offsetDb = 0.0), pcm(100.0, 0.5), 4800).drop(2).average()
        // A-weighting at 100 Hz is -19.1 dB relative to 1 kHz.
        assertEquals(-19.1, low - flat, 0.6)
    }

    @Test fun silenceStaysAtTheFloor() {
        val levels = SoundMeter(offsetDb = 0.0).add(ShortArray(48_000))
        assertEquals(8, levels.size)
        for (l in levels) assertEquals(-240.0, l, 1e-6)
    }

    @Test fun theOffsetMovesEveryLevelEqually() {
        val a = run(SoundMeter(offsetDb = 80.0), pcm(1000.0, 0.2), 4800)
        val b = run(SoundMeter(offsetDb = 95.0), pcm(1000.0, 0.2), 4800)
        for (i in a.indices) assertEquals(15.0, b[i] - a[i], 1e-9)
    }

    @Test fun louderSoundsReadHigher() {
        val levels = listOf(0.01, 0.1, 0.5).map { run(SoundMeter(), pcm(1000.0, it), 4800).last() }
        assertTrue(levels[0] < levels[1] && levels[1] < levels[2])
        assertEquals(20.0, levels[1] - levels[0], 0.3)
    }
}
