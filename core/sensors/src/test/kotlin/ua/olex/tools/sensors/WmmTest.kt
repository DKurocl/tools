package ua.olex.tools.sensors

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WmmTest {
    private fun resource(name: String) = checkNotNull(javaClass.classLoader!!.getResource(name)) { "Missing $name" }.readText()
    private val wmm = Wmm(resource("WMM.COF"))

    @Test fun oracleReproducesNoaasOwnTestValues() {
        var rows = 0
        for (line in resource("WMM2025_TEST_VALUES.txt").lines()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.trim().split(Regex("\\s+")).map { it.toDouble() }
            val f = wmm.field(latDeg = p[2], lonDeg = p[3], heightKm = p[1], year = p[0])
            assertEquals("X at $line", p[4], f.x, 1.0)
            assertEquals("Y at $line", p[5], f.y, 1.0)
            assertEquals("Z at $line", p[6], f.z, 1.0)
            assertEquals("declination at $line", p[10], f.declination, 0.01)
            rows++
        }
        assertTrue("NOAA test rows read: $rows", rows >= 10)
    }

    @Test fun khmelnytskyiDeclinationMatchesWmmWithinHalfADegree() {
        val lat = 49.4229
        val lon = 26.9871
        val time = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, Calendar.NOVEMBER, 30) }.timeInMillis
        val year = 2026.0 + (333.0 / 365.0)
        val expected = wmm.field(lat, lon, 0.3, year).declination
        val actual = Declination.at(lat, lon, 300.0, time)
        println("Khmelnytskyi declination: WMM2025 %.2f deg, platform %.2f deg".format(expected, actual))
        // East of Greenwich and in the right ballpark before the exact comparison.
        assertTrue("expected an eastern declination, got $expected", expected in 5.0..12.0)
        assertEquals(expected, actual, 0.5)
    }
}
