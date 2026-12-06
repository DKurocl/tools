package @PACKAGE@

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.olex.family.*
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w448dp-h950dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryTest {
    @get:Rule val compose = createComposeRule()

    private fun capture(screen: String, variant: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val folder = File("build/reports/ui-previews").apply { mkdirs() }
        folder.resolve("$screen-$variant.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun tab(label: String) {
        compose.onNodeWithText(label).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
    }

    /** Drive the activity's own composable, including empty, populated and selection states. */
    private fun gallery(variant: String, dark: Boolean, scale: Float) {
        var specimens by androidx.compose.runtime.mutableStateOf(false)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
                FamilyTheme(dark = dark) {
                    Surface(Modifier.fillMaxSize(), color = Surfaces.page) {
                        if (specimens) AdditionalStates() else CounterApp("Counter")
                    }
                }
            }
        }
        capture("count", variant)
        tab("History")
        capture("empty-history", variant)
        compose.onNodeWithText("Open counter").performClick()
        compose.onNodeWithContentDescription("Add").performClick()
        compose.onNodeWithText("Count increased to 1").assertExists()
        capture("added", variant)
        val action = compose.onNodeWithContentDescription("Add").fetchSemanticsNode().boundsInRoot
        val message = compose.onNodeWithText("Count increased to 1").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("Snackbar covers the FAB", action.bottom <= message.top)
        compose.mainClock.advanceTimeBy(6000)
        tab("Settings")
        compose.onNodeWithText("Enable counting").assertIsOn()
        capture("settings", variant)
        compose.onNodeWithText("Unit").performClick()
        compose.onNodeWithText("Sets").performClick().assertIsSelected()
        capture("choose-unit", variant)
        compose.onNodeWithContentDescription("Back").performClick()
        tab("History")
        capture("history-total", variant)
        compose.onNodeWithText("Entries").performClick()
        capture("history-entries", variant)
        compose.runOnIdle { specimens = true }
        capture("component-states", variant)
    }

    @Test fun light() = gallery("light", false, 1f)
    @Test fun dark() = gallery("dark", true, 1f)
    @Test fun largeLight() = gallery("light-200", false, 2f)
    @Test fun largeDark() = gallery("dark-200", true, 2f)
}

/** States that the counter's default session does not display together. */
@Composable
private fun AdditionalStates() {
    val reveal = remember { RevealState(1f) }
    val compact = remember { FabState().apply { expanded = false } }
    Column(Modifier.splashReveal(reveal)) {
        FamilyTopBar("Status", null, actions = { HeaderAction(Glyph.SETTINGS, "Settings", {}) })
        val bad = Status.bad()
        HeroCard(Modifier.cardPress(), container = bad.paper) {
            androidx.compose.material3.Text("Needs attention", color = bad.ink)
        }
        val warning = Status.warn()
        HeroCard(container = warning.paper) { androidx.compose.material3.Text("Paused", color = warning.ink) }
        SwitchRow(RowPlace.Alone, "Use notifications", "Permission required", false, enabled = false) {}
        FamilyFab("Add", Glyph.ADD, compact, {})
        FamilyNavBar(listOf(NavItem("Count", "home"), NavItem("Settings", "settings"), NavItem("History", "history")), 1, {}, floating = true)
    }
}
