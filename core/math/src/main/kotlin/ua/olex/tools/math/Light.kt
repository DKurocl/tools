package ua.olex.tools.math

/** Lux statistics for the light tool. */
class LuxStats {
    var current = Double.NaN
        private set
    var max = Double.NEGATIVE_INFINITY
        private set
    private var sum = 0.0
    private var count = 0

    val average: Double get() = if (count == 0) Double.NaN else sum / count

    fun add(lux: Double) {
        require(lux >= 0.0)
        current = lux
        if (lux > max) max = lux
        sum += lux
        count++
    }

    fun reset() {
        current = Double.NaN
        max = Double.NEGATIVE_INFINITY
        sum = 0.0
        count = 0
    }
}

/** A few everyday values to compare a reading with. */
object LuxReference {
    val values: List<Pair<String, Double>> = listOf(
        "Moonlight" to 1.0,
        "Living room" to 50.0,
        "Office" to 500.0,
        "Overcast day" to 1_000.0,
        "Daylight" to 10_000.0,
        "Direct sun" to 100_000.0,
    )

    /** The closest reference at or below the reading, or null under the lowest. */
    fun nearestBelow(lux: Double): Pair<String, Double>? = values.lastOrNull { it.second <= lux }
}
