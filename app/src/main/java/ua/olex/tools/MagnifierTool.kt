package ua.olex.tools

import android.Manifest
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale
import ua.olex.family.FamilyChip
import ua.olex.family.Glyph
import ua.olex.family.PageScaffold
import ua.olex.tools.math.MagnifierFilter

/** What the open camera lets the page do. */
interface CameraControls {
    val maxZoom: Float
    val hasTorch: Boolean
    fun zoom(ratio: Float)
    fun torch(on: Boolean)
}

/** The back camera for a preview. Closing the returned handle releases the camera; the camera also stops by itself when [LifecycleOwner] stops. */
interface MagnifierCamera {
    fun open(owner: LifecycleOwner, surface: Preview.SurfaceProvider, onReady: (CameraControls) -> Unit): AutoCloseable
}

class CameraXMagnifier(private val context: android.content.Context) : MagnifierCamera {
    override fun open(owner: LifecycleOwner, surface: Preview.SurfaceProvider, onReady: (CameraControls) -> Unit): AutoCloseable {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var closed = false
        future.addListener({
            if (closed) return@addListener
            val p = future.get()
            provider = p
            val preview = Preview.Builder().build().also { it.surfaceProvider = surface }
            p.unbindAll()
            val camera = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            onReady(object : CameraControls {
                override val maxZoom: Float get() = camera.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
                override val hasTorch: Boolean get() = camera.cameraInfo.hasFlashUnit()
                override fun zoom(ratio: Float) { camera.cameraControl.setZoomRatio(ratio) }
                override fun torch(on: Boolean) { camera.cameraControl.enableTorch(on) }
            })
        }, ContextCompat.getMainExecutor(context))
        return AutoCloseable { closed = true; provider?.unbindAll() }
    }
}

/** The bitmap with the filter baked in, for saving what the screen shows. */
internal fun Bitmap.filtered(filter: MagnifierFilter): Bitmap {
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(out).drawBitmap(this, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(filter.matrix()) })
    return out
}

@Composable
fun MagnifierTool(services: ToolServices, onBack: () -> Unit) {
    PermissionGate(Manifest.permission.CAMERA, "Magnifier", Glyph.ZOOM_IN, "Camera access",
        "The magnifier shows what the back camera sees, larger. The camera is on only while this page is open, and nothing is saved unless you tap Save.", onBack = onBack) {
        MagnifierLive(services, onBack)
    }
}

@Composable
private fun MagnifierLive(services: ToolServices, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FIT_CENTER } }
    var controls by remember { mutableStateOf<CameraControls?>(null) }
    DisposableEffect(owner, services.camera) {
        val handle = services.camera.open(owner, view.surfaceProvider) { controls = it }
        onDispose { handle.close(); controls = null }
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var torchOn by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(MagnifierFilter.Normal) }
    var frozen by remember { mutableStateOf<Bitmap?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(controls) { controls?.zoom(zoom); controls?.torch(torchOn) }
    val effect = remember(filter) {
        if (filter == MagnifierFilter.Normal) null else RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(filter.matrix())).asComposeRenderEffect()
    }
    MagnifierScreen(
        preview = { AndroidView({ view }, Modifier.fillMaxSize().graphicsLayer { renderEffect = effect }) },
        frozen = frozen?.asImageBitmap(), filter = filter, maxZoom = controls?.maxZoom ?: 1f, zoom = zoom,
        onZoom = { zoom = it; controls?.zoom(it) },
        hasTorch = controls?.hasTorch == true, torchOn = torchOn, onTorch = { torchOn = it; controls?.torch(it) },
        onFilter = { filter = it }, note = note,
        onFreeze = { if (frozen == null) frozen = view.bitmap else { frozen = null; note = null } },
        onSave = {
            val shot = frozen
            if (shot != null) {
                val uri = services.photos.save(shot.filtered(filter), "Magnifier-" + System.currentTimeMillis())
                note = if (uri != null) "Saved to Pictures/Tools." else "Could not save the picture."
            }
        },
        onBack = onBack,
    )
}

@Composable
fun MagnifierScreen(
    preview: @Composable () -> Unit, frozen: ImageBitmap?, filter: MagnifierFilter, maxZoom: Float, zoom: Float, onZoom: (Float) -> Unit,
    hasTorch: Boolean, torchOn: Boolean, onTorch: (Boolean) -> Unit, onFilter: (MagnifierFilter) -> Unit, note: String?, onFreeze: () -> Unit, onSave: () -> Unit, onBack: () -> Unit,
) {
    PageScaffold("Magnifier", onBack) {
        Adaptive(visual = { landscape ->
            Box(Modifier.fillMaxWidth().aspectRatio(if (landscape) 4f / 3f else 3f / 4f).heightIn(max = 520.dp).clip(RoundedCornerShape(28.dp))) {
                if (frozen != null) Image(frozen, "Frozen frame", Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(filter.matrix())))
                else preview()
            }
        }) {
            BigReading(String.format(Locale.US, "%.1f\u00D7", zoom), if (frozen != null) "Frame frozen" else null)
            if (maxZoom > 1.05f) Slider(value = zoom, onValueChange = onZoom, valueRange = 1f..maxZoom, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in MagnifierFilter.entries) FamilyChip(f.label, f == filter, { onFilter(f) })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolButton(if (frozen != null) "Resume" else "Freeze", onFreeze, Modifier.weight(1f))
                if (frozen != null) ToolButton("Save", onSave, Modifier.weight(1f))
                else if (hasTorch) ToolButton(if (torchOn) "Light off" else "Light on", { onTorch(!torchOn) }, Modifier.weight(1f), outlined = true)
            }
            if (note != null) AccuracyNote(note)
            AccuracyNote("Zoom is the camera's own; past its optical range it is digital and gets softer. Freeze keeps the frame so you can read it without holding still.")
        }
    }
}
