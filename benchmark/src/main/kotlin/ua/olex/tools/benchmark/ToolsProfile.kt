package ua.olex.tools.benchmark

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Activate the tile's accessibility action even when the grid is settling after a scroll. */
private fun AccessibilityNodeInfo.tileButton(title: String): AccessibilityNodeInfo? {
    if (text?.toString() == title && isVisibleToUser) {
        var button: AccessibilityNodeInfo? = this
        while (button != null && !button.isClickable) button = button.parent
        return button
    }
    for (index in 0 until childCount) {
        getChild(index)?.tileButton(title)?.let { return it }
    }
    return null
}

/** The home grid is longer than the screen: scroll until the tile is there. */
private fun UiDevice.scrollToTile(name: String) {
    val target = By.pkg("ua.olex.tools").text(name)
    val x = displayWidth / 3
    val top = displayHeight / 3
    val bottom = displayHeight * 3 / 4
    for ((start, end) in listOf(bottom to top, top to bottom)) {
        repeat(5) {
            if (hasObject(target)) return
            // Swipe inside a tile, away from the gutter and the system navigation edge.
            // Compose does not always emit the scroll-finished event expected by UiObject2.scroll.
            swipe(x, start, x, end, 24)
            waitForIdle()
        }
    }
    check(hasObject(target)) { "Could not reach $name on the home grid" }
}

/** Opens a tool from the home grid, waits for its page, and comes back. */
private fun MacrobenchmarkScope.visit(tool: String) {
    device.scrollToTile(tool)
    val home = By.pkg("ua.olex.tools").text("Tools")
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val deadline = SystemClock.uptimeMillis() + 8_000
    var activated = false
    while (!activated && SystemClock.uptimeMillis() < deadline) {
        val root = automation.rootInActiveWindow
        val button = root?.takeIf { it.packageName == "ua.olex.tools" }?.tileButton(tool)
        activated = button?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        if (!activated) SystemClock.sleep(100)
    }
    check(activated) { "Could not activate the $tool tile" }
    check(device.wait(Until.gone(home), 8_000)) { "$tool did not finish opening" }
    check(device.wait(Until.hasObject(By.pkg("ua.olex.tools").desc("Back")), 8_000)) { "$tool did not open" }
    check(device.hasObject(By.pkg("ua.olex.tools").text(tool))) { "Expected the $tool page" }
    device.pressBack()
    check(device.wait(Until.hasObject(By.pkg("ua.olex.tools").text("Tools")), 8_000)) { "Home did not return after $tool" }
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
