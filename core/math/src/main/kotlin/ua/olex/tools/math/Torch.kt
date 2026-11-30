package ua.olex.tools.math

import kotlin.math.roundToInt

/**
 * The torch's real brightness steps: a phone reports a maximum strength level (1 when it cannot
 * dim). The slider has exactly that many positions, never more.
 */
class TorchLevels(val maxLevel: Int) {
    init { require(maxLevel >= 1) { "A torch has at least one level" } }

    /** Number of distinct brightness levels. */
    val steps: Int get() = maxLevel

    /** The level for a slider position 0..1, from 1 (dimmest) to [maxLevel]. */
    fun levelFor(position: Double): Int = if (maxLevel == 1) 1 else (1 + position.coerceIn(0.0, 1.0) * (maxLevel - 1)).roundToInt()

    /** The slider position of a level. */
    fun positionFor(level: Int): Double = if (maxLevel == 1) 1.0 else (level.coerceIn(1, maxLevel) - 1).toDouble() / (maxLevel - 1)
}

/** Morse "SOS" as (on, milliseconds) pairs, one unit per dot: dot 1, dash 3, gaps 1 inside a letter, 3 between letters, 7 after the word. */
object Sos {
    fun pattern(unitMs: Long = 250): List<Pair<Boolean, Long>> {
        val dot = true to unitMs
        val dash = true to unitMs * 3
        val gap = false to unitMs
        val letterGap = false to unitMs * 3
        val s = listOf(dot, gap, dot, gap, dot)
        val o = listOf(dash, gap, dash, gap, dash)
        return s + letterGap + o + letterGap + s + (false to unitMs * 7)
    }
}
