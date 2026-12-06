package ua.olex.tools

import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.olex.family.FamilyTheme
import ua.olex.family.Surfaces
import ua.olex.tools.math.LevelCalibration
import ua.olex.tools.math.Vec3

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RenderContractsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun floatingActionNeverCoversTheSaveAction() {
        rule.setContent { FamilyTheme { Screens.all.first { it.first == "measure-distance" }.second() } }
        val save = rule.onNodeWithText("Save").performScrollTo().fetchSemanticsNode().boundsInRoot
        val fab = rule.onNodeWithContentDescription("Add point").fetchSemanticsNode().boundsInRoot
        assertTrue("Save and Add point overlap", save.bottom <= fab.top)
    }

    @Test fun largeMagnifierChoicesHaveDistinctFullWidthRows() {
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, 2f)) {
                FamilyTheme { Screens.all.first { it.first == "magnifier" }.second() }
            }
        }
        val high = rule.onNodeWithText("High contrast").performScrollTo().fetchSemanticsNode()
        val inverted = rule.onNodeWithText("Inverted").performScrollTo().fetchSemanticsNode()
        assertTrue(high.size.width > 400 && high.size.width == inverted.size.width)
    }

    @Test fun completeSensorNameRemainsReadableAtLargeFont() {
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, 2f)) {
                FamilyTheme { Screens.all.first { it.first == "sensor-detail-long" }.second() }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("Uncalibrated secondary magnetic field sensor")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val text = layouts.single()
        assertTrue(!text.hasVisualOverflow && (0 until text.lineCount).none(text::isLineEllipsized))
    }

    @Test fun tiltedBubbleHasContrastAgainstTheLightPage() {
        val g = Vec3(1.7, 0.0, 9.66)
        rule.setContent { FamilyTheme(dark = false) {
            Box(Modifier.testTag("instrument").background(Surfaces.page)) { FlatBubble({ g }, LevelCalibration()) }
        } }
        val pixels = rule.onNodeWithTag("instrument").captureToImage().toPixelMap()
        val background = pixels[10, 10].luminance()
        // Ten degrees of tilt moves the bubble nearly all the way to the right.
        val bubble = pixels[(pixels.width * 0.87f).toInt(), pixels.height / 2].luminance()
        val ratio = (maxOf(background, bubble) + 0.05f) / (minOf(background, bubble) + 0.05f)
        assertTrue("Bubble contrast: $ratio", ratio >= 3f)
    }
}
