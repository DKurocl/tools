package ua.olex.tools

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

/** The phone turned on its side: the same screens, which scroll, rendered so the layout can be looked at. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w915dp-h412dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LandscapeGalleryTest {
    @get:Rule val compose = createComposeRule()

    private val names = listOf("home", "level-flat", "compass", "sound", "torch-on", "magnifier", "measure-distance", "sensors")

    @Test fun rendersTheKeyScreensInLandscape() {
        File("build/reports/ui-previews").mkdirs()
        val screens = Screens.all.filter { it.first in names }
        var index by mutableIntStateOf(0)
        compose.setContent { FamilyTheme { Surface(Modifier.fillMaxSize(), color = Surfaces.page) { screens[index].second() } } }
        for (i in screens.indices) {
            compose.runOnIdle { index = i }
            compose.waitForIdle()
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File("build/reports/ui-previews/landscape-${screens[i].first}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
