package ua.olex.tools.math

/** The magnifier's filters as 4x5 colour matrices (Android's ColorMatrix layout: rows R, G, B, A; offsets in 0..255). */
enum class MagnifierFilter(val label: String) {
    Normal("Normal"), HighContrast("High contrast"), Inverted("Inverted");

    fun matrix(): FloatArray = when (this) {
        Normal -> floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        Inverted -> floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        )
        // Luminance, then stretched about mid grey: dark text gets darker and paper brighter.
        HighContrast -> {
            val k = 2.4f
            val r = 0.2126f * k; val g = 0.7152f * k; val b = 0.0722f * k
            val off = 127.5f * (1 - k)
            floatArrayOf(
                r, g, b, 0f, off,
                r, g, b, 0f, off,
                r, g, b, 0f, off,
                0f, 0f, 0f, 1f, 0f,
            )
        }
    }

    /** Applies the matrix to one RGB colour (0..255 each), clamped. Used for tests and the saved picture's preview. */
    fun apply(r: Int, g: Int, b: Int): Triple<Int, Int, Int> {
        val m = matrix()
        fun row(i: Int) = (m[i * 5] * r + m[i * 5 + 1] * g + m[i * 5 + 2] * b + m[i * 5 + 4]).toInt().coerceIn(0, 255)
        return Triple(row(0), row(1), row(2))
    }
}
