package ua.olex.tools

import java.util.Locale
import kotlin.math.abs

/** Readings as the screens write them: one decimal, no negative zero, a plain minus. */
object Format {
    private fun clean(v: Double, digits: Int): String {
        val s = String.format(Locale.US, "%.${digits}f", v)
        return if (s.trimStart('-').all { it == '0' || it == '.' }) s.trimStart('-') else s
    }

    fun degrees(v: Double, digits: Int = 1) = clean(v, digits) + "°"

    fun signedDegrees(v: Double): String = (if (v > 0.05) "+" else "") + degrees(v)

    fun heading(v: Double) = String.format(Locale.US, "%.0f", v).let { if (it == "360") "0" else it } + "°"

    fun lux(v: Double): String = when {
        v.isNaN() -> "-"
        v < 10 -> String.format(Locale.US, "%.1f\u00A0lx", v)
        else -> String.format(Locale.US, "%,.0f\u00A0lx", v)
    }

    fun microTesla(v: Double, signed: Boolean = false) = (if (signed && v > 0.05) "+" else "") + clean(v, 1) + " µT"

    fun percentSlope(deg: Double): String {
        val t = Math.tan(Math.toRadians(deg)) * 100
        return if (abs(deg) >= 89.5) "-" else clean(t, 1) + "\u00A0%"
    }
}
