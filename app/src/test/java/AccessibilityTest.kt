package ua.olex.tools

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import org.junit.Assert.assertEquals

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasClickAction
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.olex.family.FamilyTheme
import ua.olex.family.Surfaces

/**
 * Walks every screen of the gallery and fails on anything TalkBack or a thumb would trip on: a
 * tappable thing smaller than 48 dp, or tappable with no text and no description to read out.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccessibilityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun torchAnnouncesItsRoleStateAndBrightnessUnit() {
        compose.setContent { FamilyTheme { Screens.all.first { it.first == "torch-on" }.second() } }
        val toggle = compose.onNodeWithContentDescription("Torch switch").fetchSemanticsNode().config
        assertEquals(Role.Switch, toggle[SemanticsProperties.Role])
        assertEquals(ToggleableState.On, toggle[SemanticsProperties.ToggleableState])
        val slider = compose.onNodeWithContentDescription("Brightness").fetchSemanticsNode().config
        assertEquals("4 of 5", slider[SemanticsProperties.StateDescription])
        assertTrue(slider.contains(SemanticsActions.SetProgress))
    }

    @Test fun everyTappableThingIsBigEnoughAndHasAName() {
        var index by androidx.compose.runtime.mutableIntStateOf(0)
        compose.setContent { FamilyTheme { Surface(Modifier.fillMaxSize(), color = Surfaces.page) { Screens.all[index].second() } } }
        val problems = mutableListOf<String>()
        for (i in Screens.all.indices) {
            compose.runOnIdle { index = i }
            compose.waitForIdle()
            val inPage = compose.onAllNodes(hasClickAction() and hasAnyAncestor(hasScrollAction()))
            val inPageIds = inPage.fetchSemanticsNodes().map { it.id }.toSet()
            val all = compose.onAllNodes(hasClickAction())
            for (index in all.fetchSemanticsNodes().indices) {
                val control = all[index]
                if (control.fetchSemanticsNode().id in inPageIds) control.performScrollTo()
                val node = control.fetchSemanticsNode()
                // The area a finger can hit: Material components widen it beyond what they draw.
                val dpW = node.touchBoundsInRoot.width / 2f
                val dpH = node.touchBoundsInRoot.height / 2f
                val enabled = node.config.getOrNull(SemanticsProperties.Disabled) == null
                val named = node.config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true ||
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.isNotEmpty() == true
                if (enabled && (dpW < 48f || dpH < 48f)) problems += "${Screens.all[i].first}: tappable ${dpW}x${dpH} dp"
                if (!named) problems += "${Screens.all[i].first}: tappable without a name"
            }
        }
        assertTrue("Accessibility problems:\n" + problems.distinct().joinToString("\n"), problems.isEmpty())
    }
}
