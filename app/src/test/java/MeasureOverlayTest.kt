package ua.olex.tools

import com.google.ar.core.ArCoreApk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ua.olex.tools.math.MeasureMode
import ua.olex.tools.math.Vec3

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MeasureOverlayTest {
    private val identity = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
    private fun perspective(near: Float = 0.05f, far: Float = 100f) = FloatArray(16).also {
        it[0] = 1f; it[5] = 1f; it[10] = -(far + near) / (far - near); it[11] = -1f; it[14] = -2f * far * near / (far - near)
    }
    private fun snapshot(vararg p: Vec3) = ArSnapshot(true, true, null, p.toList(), identity, perspective(), 1000, 1000)

    @Test fun everyAvailabilityMapsToAState() {
        val expected = mapOf(
            ArCoreApk.Availability.SUPPORTED_INSTALLED to ArState.Ready,
            ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED to ArState.NotInstalled,
            ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD to ArState.TooOld,
            ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE to ArState.NotSupported,
            ArCoreApk.Availability.UNKNOWN_CHECKING to ArState.Checking,
            ArCoreApk.Availability.UNKNOWN_ERROR to ArState.Unknown,
            ArCoreApk.Availability.UNKNOWN_TIMED_OUT to ArState.Unknown,
        )
        for ((availability, state) in expected) assertEquals(availability.name, state, availability.toArState())
        assertEquals("every availability is handled", ArCoreApk.Availability.entries.size, expected.size)
    }

    @Test fun aChainDrawsOneLabelledLineBetweenTwoPoints() {
        // Two points one metre apart, two metres in front of the camera.
        val o = buildOverlay(snapshot(Vec3(-0.5, 0.0, -2.0), Vec3(0.5, 0.0, -2.0)), MeasureMode.Distance, imperial = false)
        assertEquals(2, o.dots.size)
        assertEquals(1, o.lines.size)
        assertEquals("1.00 m", o.lines.single().third)
        // ndc x = +-0.5 / 2 m = +-0.25, so 12.5 percent of the width either side of the middle.
        assertEquals(375f, o.dots[0].x, 0.5f)
        assertEquals(625f, o.dots[1].x, 0.5f)
        assertEquals(500f, o.dots[0].y, 0.5f)
    }

    @Test fun labelsFollowTheUnitChoice() {
        val s = snapshot(Vec3(0.0, 0.0, -1.0), Vec3(0.0254 * 12 * 3, 0.0, -1.0))
        assertEquals("3 ft 0 in", buildOverlay(s, MeasureMode.Distance, imperial = true).lines.single().third)
    }

    @Test fun pointsBehindTheCameraAreLeftOut() {
        val o = buildOverlay(snapshot(Vec3(0.0, 0.0, -1.0), Vec3(0.0, 0.0, 1.0)), MeasureMode.Distance, imperial = false)
        assertEquals(1, o.dots.size)
        assertTrue("a segment with an unseen end is not drawn", o.lines.isEmpty())
    }

    @Test fun anAreaClosesTheOutlineWithAFourthLine() {
        val room = snapshot(Vec3(-0.5, -0.5, -2.0), Vec3(0.5, -0.5, -2.0), Vec3(0.5, 0.5, -2.0), Vec3(-0.5, 0.5, -2.0))
        val o = buildOverlay(room, MeasureMode.Area, imperial = false)
        assertEquals(4, o.lines.size)
        assertTrue(o.lines.all { it.third == "1.00 m" })
    }

    @Test fun aHeightIsOneVerticalLine() {
        val s = snapshot(Vec3(0.0, -0.8, -2.0), Vec3(0.3, 0.8, -2.0))
        val o = buildOverlay(s, MeasureMode.Height, imperial = false)
        assertEquals(1, o.lines.size)
        assertEquals("1.60 m", o.lines.single().third)
        // Vertical on screen: both ends share an x.
        assertEquals(o.lines.single().first.x, o.lines.single().second.x, 0.5f)
    }
}
