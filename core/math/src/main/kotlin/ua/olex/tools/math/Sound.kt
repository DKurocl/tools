package ua.olex.tools.math

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Decibel helpers for 16-bit PCM or float samples in -1..1. */
object Decibels {
    /** Level of a block relative to full scale, 0 dBFS = a square wave at full scale. */
    fun dbfs(samples: FloatArray, from: Int = 0, to: Int = samples.size): Double {
        require(to > from)
        var sum = 0.0
        for (i in from until to) sum += samples[i].toDouble() * samples[i]
        val rms = sqrt(sum / (to - from))
        return 20.0 * log10(maxOf(rms, 1e-12))
    }

    /** Microphones are not calibrated: the owner's offset turns dBFS into an approximate dB. */
    fun approximate(dbfs: Double, offset: Double) = dbfs + offset

    fun fromShorts(pcm: ShortArray, count: Int = pcm.size): FloatArray =
        FloatArray(count) { pcm[it] / 32768f }
}

/**
 * IEC 61672 A-weighting as a cascade of three biquads (bilinear transform), normalised to 0 dB at
 * 1 kHz. Within 0.5 dB of the standard up to 6.3 kHz at 48 kHz and up to 4 kHz at 44.1 kHz; above
 * that the bilinear transform warps the top octave (about 0.6 dB low at 8 kHz at 48 kHz), which
 * moves a typical A-weighted level by far less than the microphone's own error. The sound tool asks
 * for 48 kHz first.
 */
class AWeighting(private val sampleRate: Double) {
    private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        var z1 = 0.0
        var z2 = 0.0
        fun step(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
        fun gain(hz: Double, fs: Double): Double {
            val w = 2 * PI * hz / fs
            val reN = b0 + b1 * cos(w) + b2 * cos(2 * w)
            val imN = -(b1 * sin(w) + b2 * sin(2 * w))
            val reD = 1 + a1 * cos(w) + a2 * cos(2 * w)
            val imD = -(a1 * sin(w) + a2 * sin(2 * w))
            return sqrt((reN * reN + imN * imN) / (reD * reD + imD * imD))
        }
    }

    private val stages: List<Biquad>
    private val scale: Double

    init {
        val f1 = 20.598997
        val f2 = 107.65265
        val f3 = 737.86223
        val f4 = 12194.217
        val c = 2 * sampleRate
        fun w(f: Double) = 2 * PI * f
        // Analog sections, then s -> c (1 - z^-1) / (1 + z^-1).
        // s^2 / (s + w1)^2
        val s1 = section(c, doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(1.0, 2 * w(f1), w(f1) * w(f1)))
        // s^2 / ((s + w2)(s + w3))
        val s2 = section(c, doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(1.0, w(f2) + w(f3), w(f2) * w(f3)))
        // 1 / (s + w4)^2 (unit DC gain of the analog stage is set by the final normalisation)
        val s3 = section(c, doubleArrayOf(0.0, 0.0, 1.0), doubleArrayOf(1.0, 2 * w(f4), w(f4) * w(f4)))
        stages = listOf(s1, s2, s3)
        scale = 1.0 / stages.fold(1.0) { g, b -> g * b.gain(1000.0, sampleRate) }
    }

    private fun section(c: Double, num: DoubleArray, den: DoubleArray): Biquad {
        // num/den are coefficients of s^2, s^1, s^0.
        fun poly(p: DoubleArray): DoubleArray {
            val (a, b, d) = p
            // a s^2 + b s + d with s = c (1 - z)/(1 + z) multiplied by (1 + z)^2:
            return doubleArrayOf(a * c * c + b * c + d, 2 * d - 2 * a * c * c, a * c * c - b * c + d)
        }
        val n = poly(num)
        val d = poly(den)
        return Biquad(n[0] / d[0], n[1] / d[0], n[2] / d[0], d[1] / d[0], d[2] / d[0])
    }

    fun reset() = stages.forEach { it.z1 = 0.0; it.z2 = 0.0 }

    /** One sample through the filter, for streaming without allocating. */
    fun process(x: Double): Double {
        var v = x
        for (s in stages) v = s.step(v)
        return v * scale
    }

    /** Filters [input] and returns the weighted samples. */
    fun filter(input: FloatArray): FloatArray = FloatArray(input.size) { i ->
        var x = input[i].toDouble()
        for (s in stages) x = s.step(x)
        (x * scale).toFloat()
    }

    /** Gain in dB at [hz] (for tests and the settings page). */
    fun responseDb(hz: Double): Double = 20 * log10(stages.fold(scale) { g, b -> g * b.gain(hz, sampleRate) })
}

/** Current, average (energy mean, Leq), maximum and the last 60 seconds for the sound tool. */
class SoundStats(private val seconds: Int = 60) {
    private val history = ArrayDeque<Double>()
    private var energy = 0.0
    private var count = 0

    var current = Double.NaN
        private set
    var max = Double.NEGATIVE_INFINITY
        private set

    /** Equivalent continuous level over everything added since the start. */
    val average: Double get() = if (count == 0) Double.NaN else 10 * log10(energy / count)

    /** One value per second, oldest first, at most [seconds] entries. */
    val graph: List<Double> get() = history.toList()

    fun add(db: Double) {
        current = db
        if (db > max) max = db
        energy += 10.0.pow(db / 10)
        count++
        history.addLast(db)
        while (history.size > seconds) history.removeFirst()
    }
}

/** A phase-continuous sine for the metal detector's tone: no click when the pitch changes between buffers. */
class ToneGenerator(private val sampleRate: Int) {
    private var phase = 0.0

    /** Fills [buffer] with a sine at [hz] and [amplitude] (0 to 1). */
    fun fill(buffer: ShortArray, hz: Double, amplitude: Double) {
        require(amplitude in 0.0..1.0 && hz > 0.0 && hz < sampleRate / 2.0)
        val step = 2 * PI * hz / sampleRate
        for (i in buffer.indices) {
            buffer[i] = (sin(phase) * amplitude * Short.MAX_VALUE).toInt().toShort()
            phase += step
            if (phase >= 2 * PI) phase -= 2 * PI
        }
    }

    fun reset() { phase = 0.0 }
}

/**
 * The sound meter's pipeline: 16-bit PCM in, one approximate dB(A) value out per [windowMs] (125 ms is
 * the "Fast" time weighting of a sound level meter). Samples are A-weighted, squared and averaged;
 * [offsetDb] turns dB relative to full scale into an approximate level, because phone microphones are
 * not calibrated. Feed blocks of any size: the window carries over between calls.
 */
class SoundMeter(private val sampleRate: Int = 48_000, var offsetDb: Double = 90.0, windowMs: Int = 125) {
    private val filter = AWeighting(sampleRate.toDouble())
    private val window = sampleRate * windowMs / 1000
    private var sumSquares = 0.0
    private var count = 0

    fun reset() { filter.reset(); sumSquares = 0.0; count = 0 }

    /** Returns the levels of every window completed by this block, oldest first. */
    fun add(pcm: ShortArray, length: Int = pcm.size): List<Double> {
        var out: MutableList<Double>? = null
        for (i in 0 until length) {
            val w = filter.process(pcm[i] / 32768.0)
            sumSquares += w * w
            if (++count == window) {
                val level = 10 * log10(maxOf(sumSquares / count, 1e-24)) + offsetDb
                (out ?: mutableListOf<Double>().also { out = it }).add(level)
                sumSquares = 0.0
                count = 0
            }
        }
        return out ?: emptyList()
    }
}

/**
 * What the sound page shows over a session: the latest window, the energy average (Leq) and maximum
 * of everything since the start, and one value per second for the last [graphSeconds] seconds.
 */
class SoundSession(private val windowsPerSecond: Int = 8, private val graphSeconds: Int = 60) {
    private val history = ArrayDeque<Double>()
    private var energy = 0.0
    private var count = 0
    private var secondEnergy = 0.0
    private var secondCount = 0

    var current = Double.NaN
        private set
    var max = Double.NEGATIVE_INFINITY
        private set

    val average: Double get() = if (count == 0) Double.NaN else 10 * log10(energy / count)

    /** Oldest first, one entry per completed second. */
    val graph: List<Double> get() = history.toList()

    fun add(db: Double) {
        current = db
        if (db > max) max = db
        val e = 10.0.pow(db / 10)
        energy += e; count++
        secondEnergy += e; secondCount++
        if (secondCount == windowsPerSecond) {
            history.addLast(10 * log10(secondEnergy / secondCount))
            while (history.size > graphSeconds) history.removeFirst()
            secondEnergy = 0.0; secondCount = 0
        }
    }

    fun reset() {
        history.clear(); energy = 0.0; count = 0; secondEnergy = 0.0; secondCount = 0
        current = Double.NaN; max = Double.NEGATIVE_INFINITY
    }
}
