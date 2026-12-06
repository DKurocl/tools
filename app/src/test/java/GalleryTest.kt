package ua.olex.tools

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.olex.family.FamilyTheme
import ua.olex.family.Surfaces

/**
 * The design gate: every screen of the app is rendered here in light, dark and at 200 % font into
 * build/reports/ui-previews, and CI publishes them as one contact sheet (scripts/gallery_sheet.py).
 * Add every new screen to [Screens]; a screen that is not rendered is not reviewed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class GalleryTest {
    protected open val prefix = ""
    protected open val screens get() = Screens.all
    @get:Rule val compose = createComposeRule()

    @Test fun rendersEveryScreen() {
        File("build/reports/ui-previews").mkdirs()
        val variants = listOf(Triple("light", false, 1f), Triple("dark", true, 1f), Triple("large-font", false, 2f))
        var state by mutableStateOf(0 to 0)
        compose.setContent {
            val (screen, variant) = state
            val (_, dark, scale) = variants[variant]
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, scale)) {
                FamilyTheme(dark = dark) { Surface(Modifier.fillMaxSize(), color = Surfaces.page) { androidx.compose.runtime.key(screen, variant) { screens[screen].second() } } }
            }
        }
        for (screen in screens.indices) for (variant in variants.indices) {
            compose.runOnIdle { state = screen to variant }
            compose.waitForIdle()
            val name = screens[screen].first
            if (name.endsWith("-controls")) {
                compose.onNodeWithText(if ("frozen" in name) "Resume" else "Freeze").performScrollTo()
                compose.waitForIdle()
            }
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File("build/reports/ui-previews/${prefix}${screens[screen].first}-${variants[variant].first}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
