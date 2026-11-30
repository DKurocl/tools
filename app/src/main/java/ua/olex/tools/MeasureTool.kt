package ua.olex.tools

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.PixelCopy
import android.graphics.PointF
import android.graphics.RectF
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.ar.core.Session
import com.google.ar.core.exceptions.CameraNotAvailableException
import java.util.Locale
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import ua.olex.family.ConnectedChoice
import ua.olex.family.FamilyChip
import ua.olex.family.FamilyFab
import ua.olex.family.Glyph
import ua.olex.family.PageScaffold
import ua.olex.family.rememberFabState
import ua.olex.tools.math.Measure
import ua.olex.tools.math.MeasureMode
import ua.olex.tools.math.Measurement
import ua.olex.tools.math.ScreenProjection
import ua.olex.tools.math.Units

/** Lines and dots in view pixels, ready to draw on the screen or on a saved picture. */
class Overlay(val dots: List<PointF>, val lines: List<Triple<PointF, PointF, String>>)

internal fun buildOverlay(snapshot: ArSnapshot, mode: MeasureMode, imperial: Boolean): Overlay {
    fun project(v: ua.olex.tools.math.Vec3) = ScreenProjection.project(v, snapshot.view, snapshot.projection, snapshot.width, snapshot.height)?.let { PointF(it.first, it.second) }
    val measurement = Measure.of(mode, snapshot.points)
    val dots = snapshot.points.mapNotNull(::project)
    val lines = measurement.segments.mapNotNull { s ->
        val a = project(s.a); val b = project(s.b)
        if (a != null && b != null) Triple(a, b, Units.length(s.length, imperial)) else null
    }
    return Overlay(dots, lines)
}

/** The same drawing for the live screen and for the saved picture, so what you see is what is saved. */
internal fun drawOverlay(canvas: Canvas, overlay: Overlay, density: Float) {
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; strokeWidth = 3f * density; strokeCap = Paint.Cap.ROUND; setShadowLayer(4f * density, 0f, 0f, 0xAA000000.toInt()) }
    val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; setShadowLayer(4f * density, 0f, 0f, 0xAA000000.toInt()) }
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B3B7A.toInt(); style = Paint.Style.STROKE; strokeWidth = 2f * density }
    val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC1B1B1F.toInt() }
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 14f * density; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    for ((a, b, _) in overlay.lines) canvas.drawLine(a.x, a.y, b.x, b.y, line)
    for (p in overlay.dots) { canvas.drawCircle(p.x, p.y, 7f * density, dot); canvas.drawCircle(p.x, p.y, 7f * density, ring) }
    for ((a, b, label) in overlay.lines) {
        val cx = (a.x + b.x) / 2; val cy = (a.y + b.y) / 2
        val w = text.measureText(label) + 20f * density; val h = 26f * density
        canvas.drawRoundRect(RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), h / 2, h / 2, pill)
        canvas.drawText(label, cx, cy + text.textSize * 0.35f, text)
    }
}

@Composable
fun MeasureTool(services: ToolServices, onBack: () -> Unit) {
    PermissionGate(Manifest.permission.CAMERA, "Measure", Glyph.STRAIGHTEN, "Camera access",
        "Measure places points on the surfaces the camera sees. The camera is on only while this page is open, and nothing is saved unless you tap Save.", onBack = onBack) {
        val state by rememberArState()
        if (state == ArState.Ready) MeasureLive(services, onBack) else ArUnavailablePage(state, onBack)
    }
}

@Composable
private fun MeasureLive(services: ToolServices, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val density = LocalDensity.current.density
    val session: Session? = remember { runCatching { createMeasureSession(context) }.getOrNull() }
    if (session == null) { ArUnavailablePage(ArState.Unknown, onBack); return }
    var cameraBusy by remember { mutableStateOf(false) }
    val renderer = remember(session) { ArRenderer(session) { (context as? android.app.Activity)?.display?.rotation ?: android.view.Surface.ROTATION_0 } }
    val glView = remember(renderer) {
        GLSurfaceView(context).apply {
            preserveEGLContextOnPause = true
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            setWillNotDraw(false)
        }
    }
    // The session and the GL view follow the lifecycle: the camera is released the moment the page stops.
    DisposableEffect(owner, session, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> { try { session.resume(); cameraBusy = false } catch (e: CameraNotAvailableException) { cameraBusy = true }; glView.onResume() }
                Lifecycle.Event.ON_PAUSE -> { glView.onPause(); session.pause() }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); glView.onPause(); session.pause(); session.close() }
    }
    val flow = remember(renderer) { callbackFlow { renderer.listener = { trySend(it) }; awaitClose { renderer.listener = null } }.conflate() }
    val feed = rememberFeed(flow, ArSnapshot.Empty, sampleMs = 100)
    var mode by remember { mutableStateOf(MeasureMode.Distance) }
    var imperial by remember { mutableStateOf(services.prefs.imperial) }
    var note by remember { mutableStateOf<String?>(null) }
    val slow = feed.slow.value
    MeasureScreen(
        preview = { AndroidView({ glView }, Modifier.fillMaxSize()) },
        snapshot = { feed.raw.value }, slow = slow, mode = mode, imperial = imperial, note = if (cameraBusy) "The camera is used by another app." else note,
        onMode = { mode = it; note = null; renderer.send(ArRenderer.Command.Clear) },
        onUnits = { imperial = it; services.prefs.imperial = it },
        onAdd = {
            if (slow.points.size >= mode.maxPoints) renderer.send(ArRenderer.Command.Clear)
            renderer.send(ArRenderer.Command.Add); note = null
        },
        onUndo = { renderer.send(ArRenderer.Command.Undo) },
        onClear = { renderer.send(ArRenderer.Command.Clear); note = null },
        onSave = {
            val overlay = buildOverlay(feed.raw.value, mode, imperial)
            val bitmap = Bitmap.createBitmap(glView.width, glView.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(glView, bitmap, { result ->
                if (result == PixelCopy.SUCCESS) {
                    drawOverlay(Canvas(bitmap), overlay, density)
                    val uri = services.photos.save(bitmap, "Measure-" + System.currentTimeMillis())
                    note = if (uri != null) "Saved to Pictures/Tools." else "Could not save the picture."
                } else note = "Could not capture the picture."
            }, Handler(Looper.getMainLooper()))
        },
        onBack = onBack,
    )
}

@Composable
fun MeasureScreen(
    preview: @Composable () -> Unit, snapshot: () -> ArSnapshot, slow: ArSnapshot, mode: MeasureMode, imperial: Boolean, note: String?,
    onMode: (MeasureMode) -> Unit, onUnits: (Boolean) -> Unit, onAdd: () -> Unit, onUndo: () -> Unit, onClear: () -> Unit, onSave: () -> Unit, onBack: () -> Unit,
) {
    val fab = rememberFabState()
    val density = LocalDensity.current.density
    val cs = MaterialTheme.colorScheme
    val measurement = Measure.of(mode, slow.points)
    PageScaffold("Measure", onBack, fab = fab, floatingActionButton = { FamilyFab("Add point", Glyph.ADD, fab, onAdd) }) {
        ConnectedChoice(MeasureMode.entries.map { it.label }, mode.ordinal, { onMode(MeasureMode.entries[it]) }, Modifier.fillMaxWidth())
        Adaptive(visual = { landscape ->
            Box(Modifier.fillMaxWidth().aspectRatio(if (landscape) 4f / 3f else 3f / 4f).clip(RoundedCornerShape(28.dp))) {
                preview()
                ComposeCanvas(Modifier.fillMaxSize()) {
                    val s = snapshot()
                    drawIntoCanvas { drawOverlay(it.nativeCanvas, buildOverlay(s, mode, imperial), density) }
                    // The reticle: where the next point will go. Solid when it is on a surface.
                    val c = Offset(size.width / 2, size.height / 2)
                    val color = if (s.hitValid) Color.White else Color.White.copy(alpha = 0.45f)
                    drawCircle(color, 18.dp.toPx(), c, style = Stroke(if (s.hitValid) 3.dp.toPx() else 2.dp.toPx()))
                    drawCircle(color, 3.dp.toPx(), c)
                }
                slow.hint?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.align(Alignment.TopCenter).padding(12.dp)
                        .clip(RoundedCornerShape(50)).background(Color(0xAA000000)).padding(horizontal = 14.dp, vertical = 6.dp))
                }
            }
        }) {
            val (value, caption) = readout(measurement, imperial, mode)
            BigReading(value, caption)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolButton("Undo", onUndo, Modifier.weight(1f), enabled = slow.points.isNotEmpty())
                ToolButton("Clear", onClear, Modifier.weight(1f), outlined = true, enabled = slow.points.isNotEmpty())
                ToolButton("Save", onSave, Modifier.weight(1f), enabled = measurement.ready)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FamilyChip("Metric", !imperial, { onUnits(false) })
                FamilyChip("Imperial", imperial, { onUnits(true) })
            }
            if (note != null) AccuracyNote(note)
            if (mode == MeasureMode.Area && !measurement.flat) AccuracyNote("These points are not on one flat surface, so the area is approximate.")
            AccuracyNote(when (mode) {
                MeasureMode.Distance -> "Aim the circle at a surface and tap Add point for each corner. Each tap adds a segment."
                MeasureMode.Height -> "First add a point on the floor, then a point at the top."
                MeasureMode.Area -> "Add the corners of the surface in order, at least three."
            } + " Phone AR is usually within a few percent at arm's length and worse on shiny, plain or dark surfaces.")
        }
        // Room for the floating button, so it never covers the last lines when scrolled to the end.
        Spacer(Modifier.height(88.dp))
    }
}

private fun readout(m: Measurement, imperial: Boolean, mode: MeasureMode): Pair<String, String?> = when {
    !m.ready -> Pair("-", "Add ${mode.minPoints} points")
    mode == MeasureMode.Area -> Pair(Units.area(m.areaM2!!, imperial), "Perimeter " + Units.length(m.lengthM, imperial))
    mode == MeasureMode.Height -> Pair(Units.length(m.heightM!!, imperial), "Height")
    else -> Pair(Units.length(m.lengthM, imperial), "${m.segments.size} ${if (m.segments.size == 1) "segment" else "segments"}")
}
