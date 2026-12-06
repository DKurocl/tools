package ua.olex.tools

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ua.olex.family.FamilyTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundScaleTest {
    @get:Rule val rule = createComposeRule()
    @Test fun waitingValuesAndScaleAreReadableWithoutARecording() {
        rule.setContent { FamilyTheme { SoundScreen(SoundState.Empty, 90, {}, {}, {}) } }
        rule.onNodeWithText("NaN", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Last 60 seconds · dB(A)").assertExists()
        for (mark in listOf("40", "60", "80", "100")) rule.onNodeWithText(mark).assertExists()
    }
}
