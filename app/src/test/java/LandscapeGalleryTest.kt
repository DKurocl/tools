package ua.olex.tools

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w915dp-h412dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LandscapeGalleryTest : GalleryTest() {
    override val prefix = "landscape-"
    private val names = setOf("home", "level-flat", "compass", "sound", "torch-on", "magnifier", "measure-distance", "sensors")
    override val screens = Screens.all.filter { it.first in names }
}
