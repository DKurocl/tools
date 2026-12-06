package ua.olex.tools

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FrameCacheTest {
    @Test fun aFreshOwnerCanRestorePixelsAndResumeRemovesTheCopy() {
        val app = RuntimeEnvironment.getApplication() as Application
        val id = UUID.randomUUID().toString()
        val frame = Bitmap.createBitmap(12, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        FrozenFrames(app).write(id, frame)
        val next = FrozenFrames(app)
        assertEquals(Color.MAGENTA, next.read(id)!!.getPixel(6, 8))
        next.remove(id)
        assertNull(FrozenFrames(app).read(id))
    }
}
