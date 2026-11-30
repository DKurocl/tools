package ua.olex.tools.math

/** What the metal tool shows and plays for one reading. */
data class MetalReading(val magnitude: Double, val delta: Double, val level: Double, val toneHz: Double)

/**
 * Magnetic field magnitude against a baseline set when the tool opens (the mean of the first
 * [baselineSamples] readings), so the Earth's field and the phone's own are subtracted.
 */
class MetalDetector(private val baselineSamples: Int = 20, private val fullScaleMicroTesla: Double = 60.0) {
    private var sum = 0.0
    private var seen = 0
    var baseline = Double.NaN
        private set

    val isReady get() = seen >= baselineSamples

    /** 0 to 1 while the baseline is being measured. */
    val progress: Double get() = (seen.toDouble() / baselineSamples).coerceIn(0.0, 1.0)

    fun reset() {
        sum = 0.0
        seen = 0
        baseline = Double.NaN
    }

    /** Returns null while the baseline is still being measured. */
    fun add(field: Vec3): MetalReading? {
        val magnitude = field.length
        if (seen < baselineSamples) {
            sum += magnitude
            seen++
            if (seen == baselineSamples) baseline = sum / seen
            return null
        }
        val delta = magnitude - baseline
        val level = (kotlin.math.abs(delta) / fullScaleMicroTesla).coerceIn(0.0, 1.0)
        return MetalReading(magnitude, delta, level, 200.0 + 1800.0 * level)
    }
}
