package ua.olex.tools.sensors

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The World Magnetic Model 2025 evaluated straight from NOAA's coefficient file (WMM.COF), written
 * from the model report, as an independent oracle for the platform's declination. It is checked
 * against NOAA's own test values in [WmmTest] before it is trusted for anything else.
 */
class Wmm(cof: String) {
    private val epoch: Double
    private val g = Array(13) { DoubleArray(13) }
    private val h = Array(13) { DoubleArray(13) }
    private val gDot = Array(13) { DoubleArray(13) }
    private val hDot = Array(13) { DoubleArray(13) }

    init {
        val lines = cof.lines().filter { it.isNotBlank() }
        epoch = lines.first().trim().split(Regex("\\s+"))[0].toDouble()
        for (line in lines.drop(1)) {
            val p = line.trim().split(Regex("\\s+"))
            if (p.size < 6) continue
            val n = p[0].toInt(); val m = p[1].toInt()
            g[n][m] = p[2].toDouble(); h[n][m] = p[3].toDouble(); gDot[n][m] = p[4].toDouble(); hDot[n][m] = p[5].toDouble()
        }
    }

    data class Field(val x: Double, val y: Double, val z: Double) {
        val declination: Double get() = Math.toDegrees(atan2(y, x))
        val horizontal: Double get() = sqrt(x * x + y * y)
    }

    /** Field at a geodetic latitude and longitude (degrees), height above the ellipsoid in km, decimal year. */
    fun field(latDeg: Double, lonDeg: Double, heightKm: Double, year: Double): Field {
        val a = 6378.137
        val f = 1 / 298.257223563
        val e2 = f * (2 - f)
        val phi = Math.toRadians(latDeg)
        val lambda = Math.toRadians(lonDeg)
        val rc = a / sqrt(1 - e2 * sin(phi).pow(2))
        val p = (rc + heightKm) * cos(phi)
        val z = (rc * (1 - e2) + heightKm) * sin(phi)
        val r = sqrt(p * p + z * z)
        val phiG = kotlin.math.asin(z / r)
        val theta = Math.PI / 2 - phiG
        val ref = 6371.2
        val dt = year - epoch

        val sinT = sin(theta); val cosT = cos(theta)
        val pnm = Array(14) { DoubleArray(14) }
        val dpnm = Array(14) { DoubleArray(14) }
        pnm[0][0] = 1.0
        for (n in 1..12) for (m in 0..n) {
            if (n == m) {
                val k = if (n == 1) 1.0 else sqrt((2.0 * n - 1) / (2.0 * n))
                pnm[n][n] = k * sinT * pnm[n - 1][n - 1]
                dpnm[n][n] = k * (sinT * dpnm[n - 1][n - 1] + cosT * pnm[n - 1][n - 1])
            } else {
                val prev2 = if (n >= 2) pnm[n - 2][m] else 0.0
                val dprev2 = if (n >= 2) dpnm[n - 2][m] else 0.0
                val root = sqrt(maxOf(0.0, (n - 1.0).pow(2) - m.toDouble().pow(2)))
                val den = sqrt(n.toDouble().pow(2) - m.toDouble().pow(2))
                pnm[n][m] = ((2.0 * n - 1) * cosT * pnm[n - 1][m] - root * prev2) / den
                dpnm[n][m] = ((2.0 * n - 1) * (cosT * dpnm[n - 1][m] - sinT * pnm[n - 1][m]) - root * dprev2) / den
            }
        }
        var xp = 0.0; var yp = 0.0; var zp = 0.0
        for (n in 1..12) {
            val scale = (ref / r).pow(n + 2)
            for (m in 0..n) {
                val gc = g[n][m] + dt * gDot[n][m]
                val hc = h[n][m] + dt * hDot[n][m]
                val cm = cos(m * lambda); val sm = sin(m * lambda)
                xp += scale * (gc * cm + hc * sm) * dpnm[n][m]
                yp += scale * m * (gc * sm - hc * cm) * pnm[n][m] / sinT
                zp -= scale * (n + 1) * (gc * cm + hc * sm) * pnm[n][m]
            }
        }
        val psi = phiG - phi
        return Field(xp * cos(psi) - zp * sin(psi), yp, xp * sin(psi) + zp * cos(psi))
    }
}
