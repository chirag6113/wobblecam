package com.wobblecam.app.gl

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import androidx.camera.core.SurfaceRequest
import com.wobblecam.app.Anchor
import com.wobblecam.app.CharacterPackage
import com.wobblecam.app.Move
import com.wobblecam.app.Effect
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Face points in preview space: x and y in 0..1 with y pointing up. [height] is relative to the preview height. */
class FacePoints(val points: Map<Anchor, Pair<Float, Float>>, val height: Float)

/**
 * Draws camera + face warp + 3D character on its own thread, into the preview and (while recording) the video
 * encoder. Both get the same frame, so the saved video always matches the preview.
 */
class GlEngine {
    private val thread = HandlerThread("wobble-gl").apply { start() }
    private val handler = Handler(thread.looper)

    private var display = EGL14.EGL_NO_DISPLAY
    private var context = EGL14.EGL_NO_CONTEXT
    private lateinit var config: EGLConfig
    private var pbuffer: EGLSurface = EGL14.EGL_NO_SURFACE
    private var released = false

    private class Target(val surface: EGLSurface, val w: Int, val h: Int, val isEncoder: Boolean, val lying: Boolean = false)
    private var preview: Target? = null
    private var encoder: Target? = null

    private var camTexture: SurfaceTexture? = null
    private var camTexId = 0
    private var camAspect = 9f / 16f
    private var hasFrame = false
    private val camMatrix = FloatArray(16)

    private var effect: Effect? = null
    private val epoch = System.nanoTime()
    private var lastFrame = 0L
    private var filmOffset = 0L
    private var filmed = 0L
    /** When the camera took the picture that is being shown, and how many milliseconds later this drawing of it belongs. */
    private var camTime = 0L
    private var between = 0L
    /** How the phone was held for that picture. Drawing the character for a later moment would make it swim over the background. */
    private var held: FloatArray? = null

    // Written by the UI and sensor threads, read when drawing.
    @Volatile var joyX = 0f
    @Volatile var joyY = 0f
    @Volatile var scale = 1f
    @Volatile var extraYaw = 0f
    @Volatile var frontCamera = false
    /** How the screen is turned from the device's own upright position, as a Surface.ROTATION value. */
    @Volatile var screenTurn = 0
    /** Whether the camera picture is tall on this screen, the way it is turned now. Some tablets and foldables give a wide one. */
    @Volatile var tallPicture = true
    /** Part of the stage's width, on the left, that is behind something. The character stands in the middle of the rest. */
    @Volatile var stageShift = 0f
    /** The lowest part of the picture that is behind buttons, 0 to 1. Characters are put above it. */
    @Volatile var covered = 0f
    /** Device rotation in OpenGL layout, or null when the phone has no usable motion sensor. */
    @Volatile var rotation: FloatArray? = null
    /** How fast the phone is being turned, in radians a second, from the gyroscope. */
    @Volatile var turning = 0f
    @Volatile var face: FacePoints? = null
    /** How the phone is held: clockwise degrees that make the picture upright. 0, 90, 180 or 270. */
    @Volatile var turn = 0; private set
    @Volatile var stageColor: Long? = null
    /** True fills the stage with the character, for a short wide view like the one on the home screen. */
    @Volatile var stageClose = false

    private var capture: ((Bitmap) -> Unit)? = null
    private var posX = 0f
    private var posZ = -2.2f
    private var lift = 0f
    /** Where in the picture someone tapped to put the character, -1 to 1. It stays there in the room until they choose another spot. */
    private var pin: Pair<Float, Float>? = null
    private var pinMoved = false
    private var viewAspect = 9f / 16f
    /** Seconds since the character was put down by hand; it lands from a small hop. */
    private var hop = 1f
    private var yaw = 0f
    private var placed = false
    private var flat = false
    private var tracking = false
    private var settleUntil = 0L
    private var heldTurn = 0
    private var trackingSince = 0L
    private var inView = true
    /** The rug on the stage: how high up the picture it lies and half its width, both as parts of the picture's height. */
    private var rugY = .2f
    private var rugHalf = .4f
    /** Called on the drawing thread when the character leaves or returns to the picture. */
    @Volatile var onInView: ((Boolean) -> Unit)? = null
    private val smooth = HashMap<Anchor, FloatArray>()
    private var smoothHeight = 0f
    private var faceFade = 0f

    private var glb: GlbRenderer? = null
    /** The model couldn't be loaded, so there is nothing to wait for. */
    private var failed = false
    private var clip: String? = null
    private var restart = false
    /** Called on the drawing thread when a GLB character can't be shown. */
    @Volatile var onModelError: ((String) -> Unit)? = null

    private lateinit var shadow: ShadowProgram
    private lateinit var glbProgram: GlbProgram
    private lateinit var background: BackgroundProgram

    init { handler.post { initEgl() } }

    // ---- Control, callable from any thread ----

    fun setEffect(value: Effect) = post {
        effect = value
        val pal = value as? Effect.Character
        makeIdle(); glb?.release(); glb = null
        failed = false
        pal?.pack?.let { load(value, it) }
        clip = null
        if (pin == null) placed = false
        smooth.clear()
    }

    /** Plays an animation; asking for the one already playing stops it. */
    fun play(move: Move, toggle: Boolean = true) = post {
        clip = if (toggle && clip == move.clip) null else move.clip
        restart = true
    }

    private fun load(wanted: Effect, pack: CharacterPackage) = thread(name = "glb-load") {
        val result = runCatching { models.get(pack) }
        post {
            if (effect !== wanted) return@post
            makeIdle()
            result.mapCatching { glb = GlbRenderer(glbProgram, it) }.onFailure {
                failed = true
                Log.e("GlEngine", "Model ${pack.id}", it)
                onModelError?.invoke((it as? GlbException)?.message ?: "${pack.name} couldn't be loaded. Try another character.")
            }
        }
    }

    /** Draws the character into [still], or takes the next live frame when there is none. Hands the photo over on the engine thread, upright. */
    fun takePhoto(still: Still?, done: (Bitmap) -> Unit) = post { whenReady(60) { if (still == null || !develop(still, done)) capture = done } }

    /** A photo without its character is no use, so on a slow phone wait for the model, up to [tries] tenths of a second. */
    private fun whenReady(tries: Int, block: () -> Unit) {
        if (tries > 0 && glb == null && !failed && effect is Effect.Character) handler.postDelayed({ if (!released) whenReady(tries - 1, block) }, 100) else block()
    }

    /** Photos are bigger than the video and don't depend on it. The character stands where it stood when the photo was taken. */
    private fun develop(still: Still, done: (Bitmap) -> Unit): Boolean {
        val most = IntArray(1); makeIdle(); GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, most, 0)
        if (maxOf(still.picture.width, still.picture.height) > most[0]) return false
        val h = minOf(maxOf(still.picture.width, still.picture.height), PHOTO) / 16 * 16; val w = h * 9 / 16
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        for (p in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_LINEAR)
        for (p in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, still.picture, 0); still.picture.recycle()
        val now = held; if (still.pose != null) held = still.pose
        val warp = updateFace(0f); aim(w.toFloat() / h, false, 0f); held = now
        val photo = offscreen(w, h, turn) {
            GLES20.glViewport(0, 0, w, h); GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            background.drawCamera(ids[0], still.matrix, still.aspect, w.toFloat() / h, warp, 0, photo = true)
            glb?.let { shadow.draw(); it.draw() }
        }
        makeIdle(); GLES20.glDeleteTextures(1, ids, 0)
        photo?.let(done)
        return photo != null
    }

    fun resetPosition() = post { placed = false; pin = null; extraYaw = 0f }

    /** Stands the character with its feet at this point of the picture, 0 to 1 from the left and from the top, with a little hop. */
    fun placeAt(x: Float, y: Float) = post {
        if (glb == null) return@post
        pin = x * 2 - 1 to 1 - y * 2; pinMoved = false; extraYaw = 0f; hop = 0f
        pinNow()
    }

    private fun pinNow() {
        val (u, v) = pin ?: return
        val spot = Placement.at(view, tan(Math.toRadians(FOV / 2.0)).toFloat(), viewAspect, EYE, u, v)
        posX = spot.x; posZ = spot.z; lift = spot.lift; placed = true
        yaw = Math.toDegrees(atan2(-posX, -posZ).toDouble()).toFloat()
    }

    fun attachPreview(texture: SurfaceTexture, w: Int, h: Int) = post {
        detachPreviewNow()
        preview = window(texture, w, h, false)
        if (camTexture == null) tick()
    }

    /** Returns once the engine has let go of the surface, as TextureView requires. */
    fun detachPreview() = blocking { detachPreviewNow() }

    /** [lying] draws the picture a quarter turn anticlockwise, for video encoders that only take wide pictures. */
    fun startEncoding(surface: Surface, w: Int, h: Int, lying: Boolean) = blocking { filmOffset = 0L; filmed = 0L; encoder = window(surface, w, h, true, lying) }
    fun stopEncoding() = blocking { encoder?.let { makeIdle(); EGL14.eglDestroySurface(display, it.surface) }; encoder = null }

    /** Connects a CameraX preview stream. */
    fun provideCamera(request: SurfaceRequest) {
        val ok = handler.post {
            if (released) { request.willNotProvideSurface(); return@post }
            makeIdle()
            val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
            for (p in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, p, GLES20.GL_LINEAR)
            for (p in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, p, GLES20.GL_CLAMP_TO_EDGE)
            val size = request.resolution
            val texture = SurfaceTexture(ids[0]).apply {
                setDefaultBufferSize(size.width, size.height)
                setOnFrameAvailableListener({ onCameraFrame(it) }, handler)
            }
            camTexture = texture; camTexId = ids[0]; hasFrame = false
            camAspect = min(size.width, size.height).toFloat() / maxOf(size.width, size.height)
            val surface = Surface(texture)
            request.provideSurface(surface, { r -> if (!handler.post(r)) r.run() }) {
                surface.release(); texture.release()
                if (camTexture === texture) { camTexture = null; hasFrame = false }
                if (!released) GLES20.glDeleteTextures(1, ids, 0)
            }
        }
        if (!ok) request.willNotProvideSurface()
    }

    /** Renders a character on a transparent background, [seconds] into the move called [move]. [back] leaves space for jumps. Blocks; call off the main thread. */
    fun thumbnail(pal: Effect.Character, size: Int, move: String = "Wave", seconds: Float = .3f, back: Float = 1f): Bitmap? {
        var bitmap: Bitmap? = null
        val source = runCatching { models.get(pal.pack) }.getOrNull() ?: return null
        blocking {
            bitmap = offscreen(size, size) {
            GLES20.glViewport(0, 0, size, size)
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            val view = FloatArray(16); val proj = FloatArray(16); val model = FloatArray(16)
            // Low, long models (cars) are seen from the side and closer.
            val low = source.tall < .6f; val side = if (low) 1.5f else .5f
            // A group is bigger than one character, so step back until it fits.
            val far = back * if (low) 1f else maxOf(1f, source.tall / .98f, source.reach / .47f)
            Matrix.setLookAtM(view, 0, side * back, .8f, (if (low) 1.6f else 2.1f) * far, 0f, source.tall * .5f, 0f, 0f, 1f, 0f)
            Matrix.perspectiveM(proj, 0, if (low) 26f else 30f, 1f, .1f, 10f)
            Matrix.setIdentityM(model, 0)
            GlbRenderer(glbProgram, source).run {
                shadow.prepare(model, view, proj, shadowSize)
                repeat((seconds / .05f).toInt().coerceAtLeast(1)) { animate(pal.moves.find { it.label == move }?.clip, 0f, .05f, false) }; prepare(model, view, proj)
                shadow.draw(); draw(); release()
            }
            }
        }
        return bitmap
    }

    fun release() {
        handler.post {
            released = true
            handler.removeCallbacks(ticker); handler.removeCallbacks(extra)
            detachPreviewNow()
            encoder?.let { EGL14.eglDestroySurface(display, it.surface) }; encoder = null
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, pbuffer)
            EGL14.eglDestroyContext(display, context)
            // Leave the thread a moment so CameraX can hand its surface back.
            handler.postDelayed({ thread.quitSafely() }, 3000)
        }
    }

    // ---- GL thread ----

    private fun post(block: () -> Unit) { handler.post { if (!released) block() } }
    private fun blocking(block: () -> Unit) {
        val latch = CountDownLatch(1)
        if (handler.post { try { if (!released) block() } finally { latch.countDown() } }) latch.await(3, TimeUnit.SECONDS)
    }

    private fun initEgl() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0)
        config = chooseConfig(4) ?: chooseConfig(0) ?: error("No EGL config")
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        pbuffer = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        makeIdle()
        shadow = ShadowProgram(); glbProgram = GlbProgram(); background = BackgroundProgram()
    }

    private fun chooseConfig(samples: Int): EGLConfig? {
        val attrs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGLExt.EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE,
        )
        val out = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        EGL14.eglChooseConfig(display, attrs, 0, out, 0, 1, n, 0)
        return if (n[0] > 0) out[0] else null
    }

    private fun window(native: Any, w: Int, h: Int, isEncoder: Boolean, lying: Boolean = false): Target? {
        val s = EGL14.eglCreateWindowSurface(display, config, native, intArrayOf(EGL14.EGL_NONE), 0)
        if (s == null || s == EGL14.EGL_NO_SURFACE) { Log.e("GlEngine", "No surface: ${EGL14.eglGetError()}"); return null }
        return Target(s, w, h, isEncoder, lying)
    }

    private fun makeIdle() { EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context) }
    private fun detachPreviewNow() { preview?.let { makeIdle(); EGL14.eglDestroySurface(display, it.surface) }; preview = null }

    private val ticker = Runnable { tick() }
    /** Without a camera (onboarding, trending) the engine paces itself. */
    private fun tick() {
        handler.removeCallbacks(ticker)
        if (released || preview == null || camTexture != null) return
        if (stageColor != null) drawFrame()
        handler.postDelayed(ticker, 25)
    }

    private fun onCameraFrame(texture: SurfaceTexture) {
        if (released || texture !== camTexture) return
        makeIdle()
        texture.updateTexImage()
        texture.getTransformMatrix(camMatrix)
        hasFrame = true
        held = rotation
        val gap = (texture.timestamp - camTime) / 1_000_000; camTime = texture.timestamp
        between = 0L
        drawFrame()
        // In a dim room the camera slows down. Draw a few times more with the same picture, so characters don't stutter.
        handler.removeCallbacks(extra)
        pieces = if (gap in 45..250) ((gap + 16) / 33).toInt() else 1; piece = 0; pause = gap / pieces
        queueExtra()
    }
    private var pieces = 1
    private var piece = 0
    private var pause = 0L
    private val extra = Runnable { if (!released && camTexture != null && hasFrame) { between = pause * piece; drawFrame(); queueExtra() } }
    private fun queueExtra() { if (++piece < pieces) handler.postDelayed(extra, (pause - (System.nanoTime() - lastFrame) / 1_000_000).coerceAtLeast(1)) }

    private val view = FloatArray(16)
    private val proj = FloatArray(16)
    private val model = FloatArray(16)

    private fun drawFrame() {
        val targets = listOfNotNull(preview, encoder)
        if (targets.isEmpty()) return
        val now = System.nanoTime()
        val dt = ((now - lastFrame) / 1e9f).coerceIn(0f, .1f)
        lastFrame = now
        val stage = stageColor
        // The last row of the sensor matrix is the way up in the room, along the phone's own right and top edges.
        turn = held?.takeIf { stage == null }?.let { Placement.turn(it[8], it[9], turn) } ?: 0

        val warp = if (stage == null) updateFace(dt) else null
        aim(targets[0].w.toFloat() / targets[0].h, stage != null, dt)

        for (t in targets) {
            if (!EGL14.eglMakeCurrent(display, t.surface, t.surface, context)) continue
            render(t.w, t.h, stage, warp, t.lying)
            if (t.isEncoder) EGLExt.eglPresentationTimeANDROID(display, t.surface, filmTime(now))
            EGL14.eglSwapBuffers(display, t.surface)
        }
        capture?.let { done -> capture = null; offscreen(1080, 1920, turn) { render(1080, 1920, stage, warp) }?.let(done) }
    }

    /** The camera's own clock ticks evenly, drawing doesn't. Videos that follow the camera play more smoothly. */
    private fun filmTime(now: Long): Long {
        val t = camTexture?.timestamp ?: return now
        if (t == 0L) return now
        if (filmOffset == 0L) filmOffset = now - t
        filmed = maxOf(t + between * 1_000_000 + filmOffset, filmed + 1_000_000)
        return filmed
    }

    /** Moves the character on by [dt] seconds and works out where it is in a picture of this [aspect]. */
    private fun aim(aspect: Float, stage: Boolean, dt: Float) {
        if (glb != null) {
            updateCamera(aspect, stage)
            val walk = updateMotion(dt, aspect, stage)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, posX, lift + if (hop < HOP) .16f * (1 - hop / HOP) * (1 + hop / HOP) else 0f, posZ)
            Matrix.rotateM(model, 0, yaw + extraYaw, 0f, 1f, 0f)
            val s = if (stage) 1f else .85f * scale
            Matrix.scaleM(model, 0, s, s, s)
            if (!stage) checkInView()
            makeIdle()
            glb?.let { g ->
                g.animate(clip, walk, dt, restart); restart = false
                shadow.show = if (stage) 1f else (((EYE - lift) / hypot(posX, posZ).coerceAtLeast(.1f) - .04f) / .14f).coerceIn(0f, 1f)
                shadow.prepare(model, view, proj, g.shadowSize)
                g.prepare(model, view, proj)
            }
        }
    }

    private fun render(w: Int, h: Int, stage: Long?, warp: WarpUniforms?, lying: Boolean = false) {
        val aspect = if (lying) h.toFloat() / w else w.toFloat() / h
        GLES20.glViewport(0, 0, w, h)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (stage != null) background.drawStage(stage.toInt(), aspect, rugY, rugHalf, .5f + stageShift / 2)
        else if (hasFrame) {
            background.drawCamera(camTexId, camMatrix, if (tallPicture) camAspect else 1 / camAspect, aspect, warp, (4 - screenTurn) % 4, lying = lying)
        }
        glb?.let { shadow.draw(lying); it.draw(lying) }
    }

    private fun offscreen(w: Int, h: Int, angle: Int = 0, draw: () -> Unit): Bitmap? {
        val s = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0)
        if (s == null || s == EGL14.EGL_NO_SURFACE) return null
        EGL14.eglMakeCurrent(display, s, s, context)
        draw()
        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        makeIdle()
        EGL14.eglDestroySurface(display, s)
        val raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(buf) }
        return Bitmap.createBitmap(raw, 0, 0, w, h, android.graphics.Matrix().apply { postScale(1f, -1f); postRotate(angle.toFloat()) }, true)
    }

    private fun updateCamera(aspect: Float, stage: Boolean) {
        Matrix.perspectiveM(proj, 0, if (stage && stageClose) 33f else FOV, aspect, .05f, 40f)
        if (stage && stageShift > 0f) proj[8] -= stageShift
        val r = held
        // Lying flat or pointing at the ceiling there is no floor ahead to stand on, so use a fixed view until the phone is held up.
        // How far the camera points up (+1) or down (-1); r[10] is the phone's own "towards you" axis in world space.
        val up = if (r == null) 0f else -r[10]
        val nowFlat = if (flat) up < -.74f || up > .3f else up < -.85f || up > .42f
        flat = nowFlat
        // The motion sensor starts a moment after the camera. Placing the character before it has settled would leave it
        // behind or beside the camera, so keep it in front until half a second after tracking starts.
        val nowTracking = r != null && !frontCamera && !flat && !stage
        if (nowTracking != tracking) { tracking = nowTracking; settleUntil = lastFrame + 500_000_000L; trackingSince = lastFrame; placed = false; pin = null }
        // Turned in the hand: stand it in the new picture once the phone comes to rest. Not mid-video, where it would jump.
        if (turn != heldTurn) { heldTurn = turn; if (!tracking) pin = null; if (pin == null && (encoder == null || !tracking)) settleUntil = lastFrame + 700_000_000L }
        if (lastFrame < settleUntil && pin == null && hypot(joyX, joyY) < .08f) placed = false
        when {
            stage -> {
                // A group needs more room than one character, and so does anyone in a narrow picture.
                val g = glb?.source; val far = if (g == null) 1f else maxOf(if (stageClose) 1.07f else 1f, g.tall / .94f, g.reach / (if (stageClose) .62f else .9f) / (aspect * (1 - stageShift)) * .8f)
                if (stageClose) Matrix.setLookAtM(view, 0, 0f, .75f * far, 2.5f * far, 0f, .5f * far, 0f, 0f, 1f, 0f)
                else Matrix.setLookAtM(view, 0, 0f, .95f * far, 2.3f * far, 0f, .34f * far, 0f, 0f, 1f, 0f)
                val p = FloatArray(4); val q = FloatArray(4)
                Matrix.multiplyMV(q, 0, view, 0, floatArrayOf(0f, 0f, 0f, 1f), 0); Matrix.multiplyMV(p, 0, proj, 0, q, 0); rugY = p[1] / p[3] * .5f + .5f
                Matrix.multiplyMV(q, 0, view, 0, floatArrayOf(maxOf(.62f, (g?.reach ?: 0f) * 1.2f), 0f, 0f, 1f), 0); Matrix.multiplyMV(p, 0, proj, 0, q, 0); rugHalf = (p[0] / p[3] - stageShift) * .5f * aspect
            }
            r == null || frontCamera || flat -> {
                // Upright for whoever is looking, also with the phone on its side.
                val look = FloatArray(16); val roll = FloatArray(16)
                // A wide picture shows less above and below, so look down less.
                Matrix.setLookAtM(look, 0, 0f, EYE, 0f, 0f, EYE - if (turn % 180 == 0) .75f else .35f, -2.2f, 0f, 1f, 0f)
                Matrix.setRotateM(roll, 0, turn.toFloat(), 0f, 0f, 1f)
                Matrix.multiplyMM(view, 0, roll, 0, look, 0)
            }
            else -> {
                // Sensor world is Z-up, ours is Y-up. Then drop by eye height so y = 0 is the floor.
                Matrix.multiplyMM(view, 0, r, 0, Y_TO_Z_UP, 0)
                Matrix.translateM(view, 0, 0f, -EYE, 0f)
            }
        }
    }

    /**
     * Motion sensors need a few seconds to find out how the phone is held, above all when it was lying down before, and the
     * character slides away meanwhile. If it does so while the phone is being held still, it is put back where it belongs.
     */
    private fun slidAway(middle: FloatArray): Boolean {
        if (!tracking || encoder != null || turning > STILL || lastFrame - trackingSince > 12_000_000_000L || hypot(joyX, joyY) > .08f) return false
        if (middle[3] <= 0f || kotlin.math.abs(middle[0]) > middle[3] * .5f) return true
        if (turn != 0) return kotlin.math.abs(middle[1]) > middle[3] * .9f
        val p = FloatArray(4); val feet = FloatArray(4)
        Matrix.multiplyMV(p, 0, view, 0, floatArrayOf(posX, lift, posZ, 1f), 0); Matrix.multiplyMV(feet, 0, proj, 0, p, 0)
        return feet[3] <= 0f || feet[1] / feet[3] < 2 * covered - 1 - .08f
    }

    /** Just after opening, a lost character is simply put back; later the screen offers to. */
    private fun checkInView() {
        val p = FloatArray(4); val q = FloatArray(4)
        Matrix.multiplyMV(p, 0, view, 0, floatArrayOf(posX, lift + .42f * scale, posZ, 1f), 0)
        Matrix.multiplyMV(q, 0, proj, 0, p, 0)
        if (pin == null && slidAway(q)) { placed = false; return }
        val now = q[3] > 0f && kotlin.math.abs(q[0]) < q[3] * 1.15f && kotlin.math.abs(q[1]) < q[3] * 1.15f
        if (!now && pin == null && tracking && lastFrame - trackingSince < 4_000_000_000L && hypot(joyX, joyY) < .08f) { placed = false; return }
        if (now != inView) { inView = now; onInView?.invoke(now) }
    }

    /** Puts the character on the floor in front of the phone, then applies the joystick. Returns walk amount. */
    private fun updateMotion(dt: Float, aspect: Float, stage: Boolean): Float {
        if (stage) { posX = 0f; posZ = 0f; yaw = 0f; lift = 0f; return 0f }
        val tanHalf = tan(Math.toRadians(FOV / 2.0)).toFloat()
        val (hx, hz) = Placement.ahead(view, turn); viewAspect = aspect; hop += dt
        if (pin != null) {
            // While the motion sensor is still finding its feet and nobody moves, hold on to the spot in the picture.
            if (turning > STILL || hypot(joyX, joyY) > .08f || encoder != null) pinMoved = true
            if (!pinMoved && lastFrame - trackingSince < 12_000_000_000L) pinNow()
        } else if (!placed) {
            val spot = Placement.place(view, tanHalf, aspect, EYE, turn, covered)
            posX = spot.x; posZ = spot.z; lift = spot.lift
            yaw = Math.toDegrees(atan2(-posX, -posZ).toDouble()).toFloat()
            placed = true
        } else if (lift > 0f) {
            // Once the floor comes into the picture, step down onto it.
            val need = Placement.lift(view, tanHalf, aspect, EYE, turn, hypot(posX, posZ), covered)
            if (need < lift) lift = (lift + (need - lift) * min(1f, dt * 6f)).let { if (it < .005f) 0f else it }
        }
        // The joystick pushes away from whoever is holding the phone, whichever way up it is.
        val (ux, uy) = Placement.upOnScreen(turn)
        val ahead = joyX * ux + joyY * uy; val side = joyX * uy - joyY * ux
        val amount = min(1f, hypot(joyX, joyY))
        if (amount > .08f) {
            val mx = hx * ahead - hz * side; val mz = hz * ahead + hx * side
            val speed = if (amount > RUN_FROM) 2f else .9f
            val nx = posX + mx * speed * dt; val nz = posZ + mz * speed * dt
            if (hypot(nx, nz) in .4f..7f) { posX = nx; posZ = nz }
            val want = Math.toDegrees(atan2(mx, mz).toDouble()).toFloat() - extraYaw
            var diff = (want - yaw) % 360f; if (diff > 180f) diff -= 360f; if (diff < -180f) diff += 360f
            yaw += diff * min(1f, dt * 10f)
            return amount
        }
        return 0f
    }

    private fun updateFace(dt: Float): WarpUniforms? {
        val fx = effect as? Effect.Face ?: return null
        val f = face
        faceFade = (faceFade + (if (f != null) dt else -dt) * 6f).coerceIn(0f, 1f)
        if (f != null) {
            val k = if (smooth.isEmpty()) 1f else min(1f, dt * 22f)
            for ((a, p) in f.points) {
                val s = smooth.getOrPut(a) { floatArrayOf(p.first, p.second) }
                s[0] += (p.first - s[0]) * k; s[1] += (p.second - s[1]) * k
            }
            smoothHeight += (f.height - smoothHeight) * k
        }
        if (faceFade <= 0f || smooth.isEmpty()) { smooth.clear(); return null }
        val u = WarpUniforms()
        fx.warps.take(5).forEachIndexed { i, w ->
            val p = smooth[w.anchor] ?: return@forEachIndexed
            u.warps[i * 4] = p[0]; u.warps[i * 4 + 1] = p[1]
            u.warps[i * 4 + 2] = w.radius * smoothHeight; u.warps[i * 4 + 3] = w.strength * faceFade
        }
        smooth[Anchor.CENTER]?.let { c ->
            u.center[0] = c[0]; u.center[1] = c[1]; u.center[2] = smoothHeight * .62f
            u.center[3] = fx.swirl * faceFade * (.75f + .25f * sin((System.nanoTime() - epoch) / 1e9f * 1.6f))
        }
        if (fx.tint != 0) { rgb(fx.tint, u.tint); u.tint[3] = .6f * faceFade }
        return u
    }

    companion object {
        /** Parsing is the slow part, so the last few models are kept. */
        private val models = ModelCache()
        private const val FOV = 62f
        /** Long side of a photo. */
        private const val PHOTO = 2880
        private const val EYE = 1.25f
        /** Slower than this and the phone counts as held still, shaky hands included. */
        private const val STILL = .12f
        /** How long landing on a tapped spot takes, in seconds. */
        private const val HOP = .26f
        private val Y_TO_Z_UP = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 0f, 1f)
    }
}

class WarpUniforms { val warps = FloatArray(20); val center = FloatArray(4); val tint = FloatArray(4) }

internal fun rgb(color: Int, out: FloatArray) {
    out[0] = (color shr 16 and 255) / 255f; out[1] = (color shr 8 and 255) / 255f; out[2] = (color and 255) / 255f
}

private class ModelCache {
    private val recent = object : LinkedHashMap<String, LoadedGlb>(4, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, LoadedGlb>) = size > 3
    }
    /** Loads outside the lock, so a character someone is waiting for never queues behind the card pictures. */
    fun get(pack: CharacterPackage): LoadedGlb {
        synchronized(recent) { recent[pack.id] }?.let { return it }
        return LoadedGlb.load(pack).also { synchronized(recent) { recent[pack.id] = it } }
    }
}
