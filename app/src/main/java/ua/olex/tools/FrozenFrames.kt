package ua.olex.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.IOException

/** Only the opaque id enters activity saved state. Pixels stay in the app's private cache. */
internal class FrozenFrames(context: Context) {
    private val directory = File(context.cacheDir, "magnifier")
    private fun file(id: String) = File(directory, "${java.util.UUID.fromString(id)}.png")

    fun write(id: String, frame: Bitmap) {
        directory.mkdirs()
        // A task discarded from Recents has no saved-state owner to delete its frame.
        val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        directory.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        file(id).outputStream().buffered().use {
            if (!frame.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("Frame encoding failed")
        }
    }

    fun read(id: String): Bitmap? = file(id).takeIf { it.isFile }?.inputStream()?.use { BitmapFactory.decodeStream(it) }
    fun remove(id: String) { file(id).delete() }
}
