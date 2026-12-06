package ua.olex.tools.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Finds and clicks again when the node went stale: pages animate while they change. */
private fun UiDevice.clickWhenStable(selector: BySelector, attempts: Int = 5) {
    repeat(attempts) {
        waitForIdle()
        val node = checkNotNull(wait(Until.findObject(selector), 8_000)) { "Not found: $selector" }
        try { node.click(); return } catch (_: StaleObjectException) { }
    }
    error("Could not click $selector after $attempts attempts")
}

/** The home grid is longer than the screen: scroll until the tile is there. */
private fun UiDevice.scrollToTile(name: String) {
    for (direction in listOf(Direction.DOWN, Direction.UP)) {
        for (step in 0..5) {
            if (hasObject(By.text(name))) return
            val grid = findObject(By.scrollable(true)) ?: return
            grid.setGestureMargin(displayWidth / 10)
            val more = grid.scroll(direction, 0.8f)
            waitForIdle()
            if (!more) break
        }
    }
}

/** Opens a tool from the home grid, waits for its page, and comes back. */
private fun MacrobenchmarkScope.visit(tool: String) {
    device.scrollToTile(tool)
    device.clickWhenStable(By.text(tool))
    check(device.wait(Until.hasObject(By.desc("Back")), 8_000)) { "$tool did not open" }
    device.pressBack()
    check(device.wait(Until.hasObject(By.text("Tools")), 8_000)) { "Home did not return after $tool" }
}

@RunWith(AndroidJUnit4::class)
class ToolsProfile {
    @get:Rule val profile = BaselineProfileRule()

    @Test fun startup() {
        profile.collect(packageName = "ua.olex.tools", includeInStartupProfile = true) {
            pressHome()
            startActivityAndWait()
            check(device.wait(Until.hasObject(By.text("Compass")), 8_000))
        }
    }

    @Test fun tools() {
        profile.collect(packageName = "ua.olex.tools", includeInStartupProfile = false) {
            pressHome()
            startActivityAndWait()
            for (tool in listOf("Level", "Angle", "Compass", "Metal", "Light", "Sensors", "Torch")) visit(tool)
        }
    }
}
