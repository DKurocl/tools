package ua.olex.tools

import android.content.Context
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import com.google.ar.core.Anchor
import com.google.ar.core.Config
import com.google.ar.core.Coordinates2d
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import ua.olex.tools.math.Vec3

/** One frame of what the AR session knows, handed to the screen: tracked points, the camera matrices and a hint. */
class ArSnapshot(
    val tracking: Boolean, val hitValid: Boolean, val hint: String?, val points: List<Vec3>,
    val view: FloatArray, val projection: FloatArray, val width: Int, val height: Int,
) {
    companion object {
        val Empty = ArSnapshot(false, false, "Starting the camera", emptyList(), FloatArray(16), FloatArray(16), 1, 1)
    }
}

/** An ARCore session configured for measuring: surfaces both ways and depth where the phone offers it. */
fun createMeasureSession(context: Context): Session {
    val session = Session(context)
    val config = Config(session)
    if (session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) config.setDepthMode(Config.DepthMode.AUTOMATIC)
    config.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL)
    config.setUpdateMode(Config.UpdateMode.LATEST_CAMERA_IMAGE)
    config.setFocusMode(Config.FocusMode.AUTO)
    session.configure(config)
    return session
}

/**
 * The camera picture and the measuring points, on the GL thread. The picture is drawn as a full
 * screen quad from ARCore's camera texture; the points, lines and labels are drawn by the screen
 * from the matrices in each [ArSnapshot], so no other GL is needed. Tapping "add" takes the point where
 * the centre reticle hits a surface (a detected plane, a depth point or an estimated surface point).
 */
class ArRenderer(private val session: Session, private val rotation: () -> Int) : GLSurfaceView.Renderer {
    sealed interface Command {
        data object Add : Command
        data object Undo : Command
        data object Clear : Command
    }

    @Volatile var listener: ((ArSnapshot) -> Unit)? = null
    private val commands = ConcurrentLinkedQueue<Command>()
    private val anchors = ArrayList<Anchor>()
    private var width = 1
    private var height = 1
    private var viewportChanged = true
    private var texture = 0
    private var program = 0
    private var positionAttribute = 0
    private var textureAttribute = 0
    private var samplerUniform = 0
    private val quad = buffer(floatArrayOf(-1f, -1f, -1f, 1f, 1f, -1f, 1f, 1f))
    private val quadTexture = buffer(FloatArray(8))
    private val projection = FloatArray(16)
    private val view = FloatArray(16)

    fun send(command: Command) { commands.add(command) }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        texture = ids[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        program = link(VERTEX, FRAGMENT)
        positionAttribute = GLES20.glGetAttribLocation(program, "a_Position")
        textureAttribute = GLES20.glGetAttribLocation(program, "a_TexCoord")
        samplerUniform = GLES20.glGetUniformLocation(program, "sTexture")
        session.setCameraTextureName(texture)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        GLES20.glViewport(0, 0, w, h)
        width = w; height = h
        viewportChanged = true
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (viewportChanged) { session.setDisplayGeometry(rotation(), width, height); viewportChanged = false }
        val frame: Frame = try { session.update() } catch (e: CameraNotAvailableException) { return }
        if (frame.hasDisplayGeometryChanged()) {
            quad.position(0); quadTexture.position(0)
            frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quad, Coordinates2d.TEXTURE_NORMALIZED, quadTexture)
        }
        if (frame.timestamp != 0L) drawBackground()
        val camera = frame.camera
        val tracking = camera.trackingState == TrackingState.TRACKING
        val hit = if (tracking) pick(frame) else null
        while (true) {
            when (commands.poll() ?: break) {
                Command.Add -> hit?.let { anchors += it.createAnchor() }
                Command.Undo -> anchors.removeLastOrNull()?.detach()
                Command.Clear -> { anchors.forEach { it.detach() }; anchors.clear() }
            }
        }
        camera.getProjectionMatrix(projection, 0, 0.05f, 100f)
        camera.getViewMatrix(view, 0)
        val points = anchors.filter { it.trackingState == TrackingState.TRACKING }.map { a -> a.pose.let { Vec3(it.tx().toDouble(), it.ty().toDouble(), it.tz().toDouble()) } }
        val hint = when {
            tracking && hit != null -> null
            tracking -> "Aim at a surface"
            else -> when (camera.trackingFailureReason) {
                TrackingFailureReason.INSUFFICIENT_LIGHT -> "Too dark to track surfaces"
                TrackingFailureReason.EXCESSIVE_MOTION -> "Moving too fast, slow down"
                TrackingFailureReason.INSUFFICIENT_FEATURES -> "Point at a surface with some texture"
                TrackingFailureReason.CAMERA_UNAVAILABLE -> "The camera is used by another app"
                else -> "Move the phone slowly to find surfaces"
            }
        }
        listener?.invoke(ArSnapshot(tracking, hit != null, hint, points, view.copyOf(), projection.copyOf(), width, height))
    }

    /** The first hit at the centre that is a surface we trust, or null. */
    private fun pick(frame: Frame): HitResult? {
        for (h in frame.hitTest(width / 2f, height / 2f)) {
            val t = h.trackable
            if ((t is Plane && t.isPoseInPolygon(h.hitPose)) || t is DepthPoint || (t is Point && t.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL)) return h
        }
        return null
    }

    private fun drawBackground() {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glUniform1i(samplerUniform, 0)
        quad.position(0); quadTexture.position(0)
        GLES20.glVertexAttribPointer(positionAttribute, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glVertexAttribPointer(textureAttribute, 2, GLES20.GL_FLOAT, false, 0, quadTexture)
        GLES20.glEnableVertexAttribArray(positionAttribute)
        GLES20.glEnableVertexAttribArray(textureAttribute)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(positionAttribute)
        GLES20.glDisableVertexAttribArray(textureAttribute)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun link(vertex: String, fragment: String): Int {
        fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "Shader failed: " + GLES20.glGetShaderInfoLog(shader) }
            return shader
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vertex))
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fragment))
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "Program failed: " + GLES20.glGetProgramInfoLog(p) }
        return p
    }

    private companion object {
        fun buffer(values: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(values); position(0) }

        const val VERTEX = """
            attribute vec4 a_Position;
            attribute vec2 a_TexCoord;
            varying vec2 v_TexCoord;
            void main() { gl_Position = a_Position; v_TexCoord = a_TexCoord; }
        """
        const val FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 v_TexCoord;
            uniform samplerExternalOES sTexture;
            void main() { gl_FragColor = texture2D(sTexture, v_TexCoord); }
        """
    }
}
