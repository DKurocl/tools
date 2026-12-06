package ua.olex.tools

import android.animation.ValueAnimator
import android.os.PowerManager
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import ua.olex.family.FamilyTheme
import ua.olex.family.PageHost

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MotionPreferencesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun checkBackWithoutDecorativePreview() {
        var route: String? by mutableStateOf("detail")
        rule.setContent { FamilyTheme {
            PageHost(route, { null }, { if (it == null) 0 else 1 }, { route = null }) {
                Text(if (it == null) "Parent page" else "Detail page")
            }
        } }
        rule.activityRule.scenario.onActivity {
            val event = BackEventCompat(0f, 100f, 0.65f, BackEventCompat.EDGE_LEFT)
            it.onBackPressedDispatcher.dispatchOnBackStarted(event)
            it.onBackPressedDispatcher.dispatchOnBackProgressed(event)
        }
        rule.waitForIdle()
        rule.onNodeWithText("Detail page").assertExists()
        rule.onNodeWithText("Parent page").assertDoesNotExist()
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("Parent page").assertExists()
    }

    @Test fun batterySaverSuppressesTheGestureAnimation() {
        val power = rule.activity.getSystemService(PowerManager::class.java)
        shadowOf(power).setIsPowerSaveMode(true)
        checkBackWithoutDecorativePreview()
    }

    @Test fun removeAnimationsSuppressesTheGestureAnimation() {
        fun durationScale(value: Float) = ReflectionHelpers.callStaticMethod<Unit>(
            ValueAnimator::class.java, "setDurationScale", ClassParameter.from(Float::class.javaPrimitiveType!!, value))
        val previous = ValueAnimator.getDurationScale()
        try {
            durationScale(0f)
            checkBackWithoutDecorativePreview()
        } finally {
            durationScale(previous)
        }
    }
}
