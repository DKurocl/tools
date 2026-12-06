package ua.olex.tools

import androidx.compose.ui.test.onAllNodesWithContentDescription

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.camera.core.Preview
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import ua.olex.family.FamilyTheme
import ua.olex.tools.sensors.Microphone
import ua.olex.tools.sensors.Recorder
import ua.olex.tools.sensors.ToolSensors
import ua.olex.tools.sensors.TorchHardware

/** Tools against fake devices: each one opens only while its page is on screen and is closed on leaving it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class ServicesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()

    private class FakeRecorder : Recorder {
        val started = AtomicInteger(); val released = AtomicInteger()
        override fun start() { started.incrementAndGet() }
        override fun read(buffer: ShortArray): Int { Thread.sleep(2); buffer.fill(1000); return buffer.size }
        override fun stop() = Unit
        override fun release() { released.incrementAndGet() }
    }

    private class FakeTorch(override val maxLevel: Int = 5, override val defaultLevel: Int = 3) : TorchHardware {
        var state = false; var lit = 1
        val events = mutableListOf<String>()
        override val isOn get() = state
        override val level get() = if (state) lit else 1
        override fun on(level: Int) { state = true; lit = level; events += "on $level" }
        override fun off() { state = false; events += "off" }
        override fun listen(listener: (Boolean, Int) -> Unit) = AutoCloseable { }
    }

    private class FakeCamera(var unavailable: Boolean = false, val shot: Bitmap? = null) : MagnifierCamera {
        val opened = AtomicInteger(); val closed = AtomicInteger()
        override fun frame(preview: androidx.camera.view.PreviewView) = shot
        override fun open(owner: LifecycleOwner, surface: Preview.SurfaceProvider, onFailure: () -> Unit, onReady: (CameraControls) -> Unit): AutoCloseable {
            opened.incrementAndGet()
            if (unavailable) onFailure()
            return AutoCloseable { closed.incrementAndGet() }
        }
    }

    private fun services(recorder: FakeRecorder = FakeRecorder(), torch: TorchHardware? = FakeTorch(), camera: FakeCamera = FakeCamera(), createdRecorders: AtomicInteger = AtomicInteger()) = ToolServices(
        sensors = ToolSensors(app.getSystemService(android.hardware.SensorManager::class.java)), prefs = ToolPrefs(app),
        microphone = Microphone({ _, _ -> createdRecorders.incrementAndGet(); recorder }), torch = torch, camera = camera,
        photos = { _: Bitmap, _: String -> Uri.parse("content://fake/1") },
    )

    private fun show(s: ToolServices) = rule.setContent { FamilyTheme { ToolsApp(s) } }

    private fun waitFor(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < end) { rule.waitForIdle(); Thread.sleep(10) }
        assertTrue("condition not reached in time", condition())
    }

    @Test fun soundWithoutPermissionAsksFirstAndNeverTouchesTheMicrophone() {
        val created = AtomicInteger()
        show(services(createdRecorders = created))
        rule.onNodeWithText("Sound").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Microphone access").assertIsDisplayed()
        rule.onNodeWithText("Allow").assertIsDisplayed()
        assertEquals("microphone opened without permission", 0, created.get())
    }

    @Test fun soundOpensTheMicrophoneOnlyOnItsPageAndReleasesItOnLeaving() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val recorder = FakeRecorder(); val created = AtomicInteger()
        show(services(recorder, createdRecorders = created))
        assertEquals("microphone opened on the home grid", 0, created.get())
        rule.onNodeWithText("Sound").performClick()
        waitFor { recorder.started.get() == 1 }
        rule.onNodeWithText("Approximate").assertIsDisplayed()
        // Leave through the page's own back handler.
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitFor { recorder.released.get() == 1 }
        assertEquals(1, created.get())
        rule.onNodeWithText("Torch").assertIsDisplayed()
    }

    @Test fun magnifierOpensTheCameraOnlyOnItsPageAndClosesItOnLeaving() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        val camera = FakeCamera()
        show(services(camera = camera))
        assertEquals(0, camera.opened.get())
        rule.onNodeWithText("Magnifier").performClick()
        waitFor { camera.opened.get() == 1 }
        assertEquals(0, camera.closed.get())
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitFor { camera.closed.get() == 1 }
    }

    @Test fun cameraPermissionChangedInSettingsIsReadOnEachResume() {
        val camera = FakeCamera()
        show(services(camera = camera))
        rule.onNodeWithText("Magnifier").performClick()
        rule.onNodeWithText("Camera access").assertExists()
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        waitFor { camera.opened.get() == 1 }
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        shadowOf(app).denyPermissions(Manifest.permission.CAMERA)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.onNodeWithText("Camera access").assertExists()
        assertEquals(1, camera.closed.get())
    }

    @Test fun busyCameraCanBeRetriedFromItsErrorPage() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        val camera = FakeCamera(unavailable = true)
        show(services(camera = camera))
        rule.onNodeWithText("Magnifier").performClick()
        rule.onNodeWithText("Camera unavailable").assertExists()
        camera.unavailable = false
        rule.onNodeWithText("Try again").performClick()
        rule.onNodeWithText("Freeze").assertExists()
        assertEquals(2, camera.opened.get())
    }

    @Test fun microphoneRevokedWhileAwayReturnsToThePermissionPage() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val recorder = FakeRecorder()
        show(services(recorder = recorder))
        rule.onNodeWithText("Sound").performClick()
        waitFor { recorder.started.get() == 1 }
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.onNodeWithText("Microphone access").assertExists()
        assertTrue(recorder.released.get() >= 1)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun restoredFrozenPageKeepsTheCameraClosedUntilResume() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        val camera = FakeCamera(shot = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888))
        val service = services(camera = camera)
        val tester = androidx.compose.ui.test.junit4.StateRestorationTester(rule)
        tester.setContent { FamilyTheme { ToolsApp(service) } }
        rule.onNodeWithText("Magnifier").performClick()
        rule.onNodeWithText("Freeze").performClick()
        waitFor { camera.closed.get() == 1 }
        rule.onNodeWithContentDescription("Frozen frame").assertExists()
        tester.emulateSavedInstanceStateRestore()
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Frozen frame").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, camera.opened.get())
        rule.onNodeWithText("Resume").performClick()
        waitFor { camera.opened.get() == 2 }
        rule.onNodeWithContentDescription("Frozen frame").assertDoesNotExist()
        val directory = java.io.File(app.cacheDir, "magnifier")
        assertTrue(directory.listFiles().orEmpty().isEmpty())
        rule.onNodeWithText("Freeze").performClick()
        waitFor { camera.closed.get() == 2 }
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Tools").assertExists()
        assertEquals("Back must not reopen the camera during the exit animation", 2, camera.opened.get())
        assertTrue(directory.listFiles().orEmpty().isEmpty())
    }

    @Test fun magnifierWithoutPermissionShowsOnePageAndOpensNothing() {
        val camera = FakeCamera()
        show(services(camera = camera))
        rule.onNodeWithText("Magnifier").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Camera access").assertIsDisplayed()
        assertEquals(0, camera.opened.get())
    }

    @Test fun torchSwitchesOnAtTheChosenLevelAndOffAgain() {
        val torch = FakeTorch(maxLevel = 5, defaultLevel = 3)
        show(services(torch = torch))
        rule.onNodeWithText("Torch").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Brightness 3 of 5").assertIsDisplayed()
        rule.onNodeWithContentDescription("Off").assertIsDisplayed()
        rule.onNodeWithContentDescription("Torch switch").performClick()
        rule.waitForIdle()
        assertEquals(listOf("on 3"), torch.events)
        rule.onNodeWithContentDescription("Torch switch").performClick()
        rule.waitForIdle()
        assertEquals(listOf("on 3", "off"), torch.events)
    }

    @Test fun aPhoneWithoutAFlashShowsOneEmptyPage() {
        show(services(torch = null))
        rule.onNodeWithText("Torch").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("No flash sensor").assertIsDisplayed()
    }

    @Test fun sosStopsAndPutsTheTorchOutWhenThePageIsLeft() {
        val torch = FakeTorch()
        show(services(torch = torch))
        rule.onNodeWithText("Torch").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("SOS").performClick()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Brightness 3 of 5").assertIsDisplayed()
        rule.onNodeWithContentDescription("Torch switch").performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(100)
        assertTrue("SOS did not start: ${torch.events}", torch.events.contains("on 3"))
        rule.mainClock.advanceTimeBy(300)
        assertFalse("torch still lit in the gap", torch.state)
        rule.mainClock.autoAdvance = true
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        val before = torch.events.size
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeBy(5_000)
        assertEquals("the torch kept flashing after the page was left", before, torch.events.size)
        assertFalse(torch.state)
    }
}
