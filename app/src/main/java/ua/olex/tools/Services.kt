package ua.olex.tools

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import ua.olex.tools.sensors.CameraTorch
import ua.olex.tools.sensors.Microphone
import ua.olex.tools.sensors.ToolSensors
import ua.olex.tools.sensors.TorchHardware

/** Saves a picture to Pictures/Tools through MediaStore (no storage permission needed for the app's own picture). */
fun interface PhotoSaver {
    fun save(bitmap: Bitmap, name: String): Uri?
}

private class MediaStorePhotoSaver(private val context: Context) : PhotoSaver {
    override fun save(bitmap: Bitmap, name: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Tools")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) } ?: error("No output stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }
}

/** Everything the tools talk to outside the screen, built once; tests pass fakes. */
class ToolServices(
    val sensors: ToolSensors,
    val prefs: ToolPrefs,
    val microphone: Microphone,
    val torch: TorchHardware?,
    val camera: MagnifierCamera,
    val photos: PhotoSaver,
)

@Composable
fun rememberToolServices(): ToolServices {
    val context = LocalContext.current
    return remember(context) {
        ToolServices(
            sensors = ToolSensors(context.getSystemService(android.hardware.SensorManager::class.java)),
            prefs = ToolPrefs(context), microphone = Microphone.of(context), torch = CameraTorch.of(context),
            camera = CameraXMagnifier(context), photos = MediaStorePhotoSaver(context),
        )
    }
}
