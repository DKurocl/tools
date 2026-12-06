package ua.olex.tools

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ua.olex.family.FamilyTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class HomeScaleTest {
    @get:Rule val rule = createComposeRule()
    @Test fun narrowLargeFontTilesOccupySeparateRows() {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) { FamilyTheme { HomeScreen {} } }
        }
        val first = rule.onNodeWithText("Measure").fetchSemanticsNode().boundsInRoot
        val second = rule.onNodeWithText("Level").fetchSemanticsNode().boundsInRoot
        assertTrue(second.top >= first.bottom)
    }
}
