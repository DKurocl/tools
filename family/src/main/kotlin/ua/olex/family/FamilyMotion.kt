package ua.olex.family

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp

/** Clock section 8 and Settings section 6 of references/google-motion.md. Times are milliseconds. */
internal object FamilyMotion {
    val pageOffset = 48.dp
    const val pageTravel = 160
    const val pageFadeIn = 100
    const val pageFadeOut = 80
    const val backFadeIn = 120
    const val backCommit = 130
    private class Curve(x1: Float, y1: Float, x2: Float, y2: Float) {
        val compose = CubicBezierEasing(x1, y1, x2, y2)
        val platform by lazy { android.view.animation.PathInterpolator(x1, y1, x2, y2) }
    }
    private val enter = Curve(0.05f, 0.7f, 0.1f, 1f)
    private val exit = Curve(0.3f, 0f, 0.8f, 0.15f)
    val decelerate = enter.compose
    val platformDecelerate get() = enter.platform
    val platformAccelerate get() = exit.platform
    const val pillEnterDelay = 12L
    const val pillExitDelay = 6L
    const val pillFade = 40
    val pillSpring = spring<Float>(dampingRatio = 1.2f, stiffness = 2200f)
    val accelerate = exit.compose
    val backCancel = spring<Float>(dampingRatio = 0.8f, stiffness = 500f)

    // Existing kit fits. The audit distinguishes these values from frame measurements.
    val cardDown = spring<Float>(dampingRatio = 0.9f, stiffness = 1400f)
    val cardUp = spring<Float>(dampingRatio = 0.66f, stiffness = 380f)
    const val symbolPress = 90
    val symbolRelease = spring<Float>(dampingRatio = 0.5f, stiffness = 700f)
    const val symbolFill = 320
    const val symbolUnfill = 200
    val choiceOut = androidx.compose.animation.core.tween<Float>(90, easing = androidx.compose.animation.core.FastOutLinearInEasing)
    val choiceIn = androidx.compose.animation.core.tween<Float>(210, delayMillis = 90, easing = androidx.compose.animation.core.LinearOutSlowInEasing)
    const val splashIcon = 180L
    const val splashFadeDelay = 40L
    const val splashFade = 220L
    const val revealDelay = 90L
    const val reveal = 360L
}
