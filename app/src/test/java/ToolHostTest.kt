package ua.olex.tools

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor

/**
 * The battery rule, tested through the real activity: a sensor is registered only while its tool is on
 * screen and the app is started, and released the moment either stops. Sensor traces are synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class ToolHostTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val manager = RuntimeEnvironment.getApplication().getSystemService(SensorManager::class.java)
    private val shadow = shadowOf(manager)

    private fun add(type: Int, name: String = "Test sensor"): Sensor = ShadowSensor.newInstance(type).also { shadowOf(it).setName(name); shadow.addSensor(it) }

    private fun event(sensor: Sensor, vararg v: Float): SensorEvent {
        val ctor = SensorEvent::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType).apply { isAccessible = true }
        return ctor.newInstance(v.size).also { System.arraycopy(v, 0, it.values, 0, v.size); it.sensor = sensor; it.accuracy = 3; it.timestamp = 1L }
    }

    private fun back() { rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }

    @Test fun homeListsEveryToolAndRegistersNothing() {
        for (name in listOf("Measure", "Level", "Angle", "Compass", "Metal", "Light", "Sensors")) rule.onNodeWithText(name).assertIsDisplayed()
        assertTrue("sensors registered on the home grid", shadow.listeners.isEmpty())
    }

    @Test fun levelRegistersOnlyWhileItsScreenIsOpen() {
        val gravity = add(Sensor.TYPE_GRAVITY)
        rule.onNodeWithText("Level").performClick()
        rule.waitForIdle()
        assertEquals(1, shadow.listeners.size)
        // Synthetic trace: the right edge raised by 10 degrees.
        val r = Math.toRadians(10.0)
        shadow.sendSensorEventToListeners(event(gravity, (9.81 * Math.sin(r)).toFloat(), 0f, (9.81 * Math.cos(r)).toFloat()))
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        rule.onNodeWithContentDescription("10.0°").assertIsDisplayed()
        back()
        assertTrue("listener left registered after leaving the tool", shadow.listeners.isEmpty())
        rule.onNodeWithText("Compass").assertIsDisplayed()
    }

    @Test fun leavingTheAppReleasesTheSensorAndComingBackRegistersAgain() {
        add(Sensor.TYPE_LIGHT)
        rule.onNodeWithText("Light").performClick()
        rule.waitForIdle()
        assertEquals(1, shadow.listeners.size)
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.waitForIdle()
        assertTrue("listener left registered while the app is stopped", shadow.listeners.isEmpty())
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        assertEquals(1, shadow.listeners.size)
    }

    @Test fun heldLevelAndCalibrationResultSurviveTheirRespectiveTransitions() {
        add(Sensor.TYPE_GRAVITY)
        rule.onNodeWithText("Level").performClick()
        rule.onNodeWithText("Hold").performClick()
        rule.onNodeWithText("Calibrate").performClick()
        rule.onNodeWithText("Calibrated:", substring = true).assertExists()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Release").assertExists()
        rule.onNodeWithText("Level. Right edge", substring = true).assertExists()
    }

    @Test fun aMissingSensorShowsOneEmptyPage() {
        rule.onNodeWithText("Level").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("No gravity sensor").assertIsDisplayed()
        assertTrue(shadow.listeners.isEmpty())
    }

    @Test fun cancellingPredictiveBackKeepsTheSensorDetail() {
        add(Sensor.TYPE_LIGHT, "Test ambient light")
        rule.onNodeWithText("Sensors").performClick()
        rule.onNodeWithText("Test ambient light").performClick()
        rule.activityRule.scenario.onActivity {
            val event = androidx.activity.BackEventCompat(0f, 200f, 0.45f, androidx.activity.BackEventCompat.EDGE_LEFT)
            it.onBackPressedDispatcher.dispatchOnBackStarted(event)
            it.onBackPressedDispatcher.dispatchOnBackProgressed(event)
        }
        rule.waitForIdle()
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        rule.waitForIdle()
        rule.onNodeWithText("Sensor readings").assertExists()
        back()
        rule.onNodeWithText("Sensors").assertExists()
        assertTrue(shadow.listeners.isEmpty())
    }

    @Test fun theSensorsListRegistersOnlyTheSensorWhosePageIsOpen() {
        val accel = add(Sensor.TYPE_ACCELEROMETER, "Test accelerometer")
        add(Sensor.TYPE_LIGHT, "Test light")
        rule.onNodeWithText("Sensors").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Test accelerometer").assertIsDisplayed()
        assertTrue("the list must not register sensors", shadow.listeners.isEmpty())
        rule.onNodeWithText("Test accelerometer").performClick()
        rule.waitForIdle()
        assertEquals(1, shadow.listeners.size)
        assertTrue(shadow.hasListener(shadow.listeners.first(), accel))
        back()
        assertTrue(shadow.listeners.isEmpty())
        rule.onNodeWithText("Test accelerometer").assertIsDisplayed()
    }
}
