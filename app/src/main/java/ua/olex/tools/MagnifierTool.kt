package ua.olex.tools

import android.Manifest
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.olex.family.ButtonKind
import ua.olex.family.ConnectedChoice
import ua.olex.family.FamilyButton
import ua.olex.family.FamilyReading
import ua.olex.family.FamilySlider
import ua.olex.family.Glyph
import ua.olex.family.PageScaffold
import ua.olex.family.UiTokens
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
    fun frame(preview: PreviewView): Bitmap? = preview.bitmap
    fun open(owner: LifecycleOwner, surface: Preview.SurfaceProvider, onFailure: () -> Unit, onReady: (CameraControls) -> Unit): AutoCloseable
}

class CameraXMagnifier(private val context: android.content.Context) : MagnifierCamera {
    override fun open(owner: LifecycleOwner, surface: Preview.SurfaceProvider, onFailure: () -> Unit, onReady: (CameraControls) -> Unit): AutoCloseable {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var preview: Preview? = null
        var state: androidx.lifecycle.LiveData<CameraState>? = null
        val observer = androidx.lifecycle.Observer<CameraState> { if (it.error != null) onFailure() }
        var closed = false
        future.addListener({
            if (closed) return@addListener
            try {
                val p = future.get()
                provider = p
                val useCase = Preview.Builder().build().also { it.surfaceProvider = surface }
                preview = useCase
                val camera = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, useCase)
                state = camera.cameraInfo.cameraState.also { it.observe(owner, observer) }
                onReady(object : CameraControls {
                    override val maxZoom: Float get() = camera.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
                    override val hasTorch: Boolean get() = camera.cameraInfo.hasFlashUnit()
                    override fun zoom(ratio: Float) { camera.cameraControl.setZoomRatio(ratio) }
                    override fun torch(on: Boolean) { camera.cameraControl.enableTorch(on) }
                })
            } catch (_: Exception) { onFailure() }
        }, ContextCompat.getMainExecutor(context))
        return AutoCloseable { closed = true; state?.removeObserver(observer); preview?.let { provider?.unbind(it) } }
    }
}

/** The bitmap with the filter baked in, for saving what the screen shows. */
internal fun Bitmap.filtered(filter: MagnifierFilter): Bitmap {
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(out).drawBitmap(this, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(filter.matrix()) })
    return out
}

@Composable
internal fun MagnifierTool(services: ToolServices, active: Boolean, frames: FrozenFrames, frameId: String?, onFrozen: (String) -> Unit, clearFrame: () -> Unit, onBack: () -> Unit) {
    PermissionGate(Manifest.permission.CAMERA, "Magnifier", Glyph.ZOOM_IN, "Camera access",
        "The magnifier shows what the back camera sees, larger. The camera is on only while this page is open, and a frozen frame stays private until you tap Save.", onBack = onBack) {
        MagnifierLive(services, active, frames, frameId, onFrozen, clearFrame, onBack)
    }
}

@Composable
private fun MagnifierLive(services: ToolServices, active: Boolean, frames: FrozenFrames, frameId: String?, onFrozen: (String) -> Unit, clearFrame: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FIT_CENTER } }
    var controls by remember { mutableStateOf<CameraControls?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var filter by rememberSaveable { mutableStateOf(MagnifierFilter.Normal) }
    var maxZoom by rememberSaveable { mutableFloatStateOf(1f) }
    var frozen by remember { mutableStateOf<Bitmap?>(null) }
    var saving by remember { mutableStateOf(false) }
    val messages = remember { ua.olex.family.Messages() }
    LaunchedEffect(frameId) {
        if (frameId != null && frozen == null) {
            frozen = withContext(Dispatchers.IO) { frames.read(frameId) }
            if (frozen == null) { clearFrame(); messages.show("The temporary frame is unavailable.") }
        }
    }
    if (failed && frameId == null) {
        CameraUnavailable({ failed = false; attempt++ }, onBack)
        return
    }
    if (active && frameId == null) DisposableEffect(owner, services.camera, attempt) {
        val handle = services.camera.open(owner, view.surfaceProvider, { failed = true }) { controls = it }
        onDispose { handle.close(); controls = null }
    }
    var torchOn by remember { mutableStateOf(false) }
    LaunchedEffect(controls) {
        controls?.let {
            maxZoom = it.maxZoom.coerceAtLeast(1f)
            zoom = zoom.coerceIn(1f, maxZoom)
            it.zoom(zoom)
            it.torch(torchOn)
        }
    }
    val effect = remember(filter) {
        if (filter == MagnifierFilter.Normal) null else RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(filter.matrix())).asComposeRenderEffect()
    }
    MagnifierScreen(
        preview = { if (frameId == null) AndroidView({ view }, Modifier.fillMaxSize().graphicsLayer { renderEffect = effect }) },
        frozen = frozen?.asImageBitmap(), filter = filter, maxZoom = if (frameId == null) maxZoom else 1f, zoom = zoom,
        onZoom = { zoom = it; controls?.zoom(it) },
        hasTorch = controls?.hasTorch == true, torchOn = torchOn, onTorch = { torchOn = it; controls?.torch(it) },
        onFilter = { filter = it }, note = null, messages = messages,
        onFreeze = {
            if (frameId != null) {
                clearFrame()
                frozen = null
            } else if (!saving) {
                val shot = services.camera.frame(view)
                if (shot == null) messages.show("The camera has no frame yet.")
                else scope.launch {
                    saving = true
                    val id = java.util.UUID.randomUUID().toString()
                    var kept = false
                    try {
                        withContext(Dispatchers.IO) { frames.write(id, shot) }
                        ensureActive()
                        frozen = shot
                        onFrozen(id)
                        kept = true
                        torchOn = false
                    } catch (_: java.io.IOException) {
                        messages.show("Could not keep the frame. Try again.")
                    } finally {
                        if (!kept) frames.remove(id)
                        saving = false
                    }
                }
            }
        },
        onSave = {
            val shot = frozen
            if (shot != null) scope.launch {
                val uri = withContext(Dispatchers.IO) { services.photos.save(shot.filtered(filter), "Magnifier-" + System.currentTimeMillis()) }
                messages.show(if (uri != null) "Saved to Pictures/Tools." else "Could not save the picture.")
            }
        },
        onBack = onBack,
    )
}

@Composable
fun MagnifierScreen(
    preview: @Composable () -> Unit, frozen: ImageBitmap?, filter: MagnifierFilter, maxZoom: Float, zoom: Float, onZoom: (Float) -> Unit,
    hasTorch: Boolean, torchOn: Boolean, onTorch: (Boolean) -> Unit, onFilter: (MagnifierFilter) -> Unit, note: String?, onFreeze: () -> Unit, onSave: () -> Unit, onBack: () -> Unit, messages: ua.olex.family.Messages = remember { ua.olex.family.Messages() },
) {
    LaunchedEffect(note) { note?.let(messages::show) }
    PageScaffold("Magnifier", onBack, bottomBar = { ua.olex.family.MessageBar(messages) {} }) {
        Adaptive(visual = { landscape ->
            Box(Modifier.fillMaxWidth().aspectRatio(if (landscape) 4f / 3f else 3f / 4f).heightIn(max = 520.dp).clip(RoundedCornerShape(UiTokens.outerCorner))) {
                if (frozen != null) Image(frozen, "Frozen frame", Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(filter.matrix())))
                else preview()
            }
        }) {
            FamilyReading(String.format(Locale.US, "%.1f\u00D7", zoom), if (frozen != null) "Frame frozen" else null)
            if (maxZoom > 1.05f) FamilySlider("Zoom", String.format(Locale.US, "%.1f times", zoom), zoom, onZoom, range = 1f..maxZoom)
            ConnectedChoice(MagnifierFilter.entries.map { it.label }, filter.ordinal, { onFilter(MagnifierFilter.entries[it]) }, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FamilyButton(if (frozen != null) "Resume" else "Freeze", onFreeze, Modifier.weight(1f))
                if (frozen != null) FamilyButton("Save", onSave, Modifier.weight(1f))
                else if (hasTorch) FamilyButton(if (torchOn) "Light off" else "Light on", { onTorch(!torchOn) }, Modifier.weight(1f), kind = ButtonKind.OUTLINED)
            }
            AccuracyNote("Zoom is the camera's own; past its optical range it is digital and gets softer. Freeze keeps the frame so you can read it without holding still.")
        }
    }
}

@Composable
internal fun CameraUnavailable(onRetry: () -> Unit, onBack: () -> Unit) {
    PageScaffold("Magnifier", onBack) {
        ua.olex.family.EmptyState(Glyph.ZOOM_IN, "Camera unavailable", "Close other apps using the camera and try again.",
            action = "Try again", onAction = onRetry)
    }
}
