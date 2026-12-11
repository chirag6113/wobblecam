package com.wobblecam.app.gl

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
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

    private class Target(val surface: EGLSurface, val w: Int, val h: Int, val isEncoder: Boolean)
    private var preview: Target? = null
    private var encoder: Target? = null

    private var camTexture: SurfaceTexture? = null
    private var camTexId = 0
    private var camAspect = 9f / 16f
    private var hasFrame = false
    private val camMatrix = FloatArray(16)

    private var effect: Effect? = null
    private var character: Character? = null
    private var anim = Anim.IDLE
    private var animStart = 0L
    private val epoch = System.nanoTime()
    private var lastFrame = 0L

    // Written by the UI and sensor threads, read when drawing.
    @Volatile var joyX = 0f
    @Volatile var joyY = 0f
    @Volatile var scale = 1f
    @Volatile var extraYaw = 0f
    @Volatile var frontCamera = false
    /** Device rotation in OpenGL layout, or null when the phone has no usable motion sensor. */
    @Volatile var rotation: FloatArray? = null
    @Volatile var face: FacePoints? = null
    @Volatile var stageColor: Long? = null

    private var stride = 0f
    private var capture: ((Bitmap) -> Unit)? = null
    private var posX = 0f
    private var posZ = -2.2f
    private var yaw = 0f
    private var placed = false
    private var flat = false
    private var tracking = false
    private var settleUntil = 0L
    private var trackingSince = 0L
    private var inView = true
    /** Called on the drawing thread when the character leaves or returns to the picture. */
    @Volatile var onInView: ((Boolean) -> Unit)? = null
    private val smooth = HashMap<Anchor, FloatArray>()
    private var smoothHeight = 0f
    private var faceFade = 0f

    private var glb: GlbRenderer? = null
    private var clip: String? = null
    private var restart = false
    /** Called on the drawing thread when a GLB character can't be shown. */
    @Volatile var onModelError: ((String) -> Unit)? = null

    private lateinit var scene: SceneProgram
    private lateinit var glbProgram: GlbProgram
    private lateinit var background: BackgroundProgram

    init { handler.post { initEgl() } }

    // ---- Control, callable from any thread ----

    fun setEffect(value: Effect) = post {
        effect = value
        val pal = value as? Effect.Character
        character = pal?.takeIf { it.pack == null }?.let { buildCharacter(it.id) }
        makeIdle(); glb?.release(); glb = null
        pal?.pack?.let { load(value, it) }
        anim = Anim.IDLE; clip = null
        placed = false
        smooth.clear()
    }

    /** Plays an animation; asking for the one already playing stops it. */
    fun play(move: Move, toggle: Boolean = true) = post {
        val stop = toggle && anim == move.anim && clip == move.clip
        anim = if (stop) Anim.IDLE else move.anim
        clip = if (stop) null else move.clip
        restart = true
        animStart = System.nanoTime()
    }

    private fun load(wanted: Effect, pack: CharacterPackage) = thread(name = "glb-load") {
        val result = runCatching { models.get(pack) }
        post {
            if (effect !== wanted) return@post
            makeIdle()
            result.mapCatching { glb = GlbRenderer(glbProgram, it) }.onFailure {
                Log.e("GlEngine", "Model ${pack.id}", it)
                onModelError?.invoke((it as? GlbException)?.message ?: "${pack.name} couldn't be loaded. Try another character.")
            }
        }
    }

    /** Hands over the next frame as a 1080x1920 picture, on the engine thread. */
    fun takePhoto(done: (Bitmap) -> Unit) = post { capture = done }

    fun resetPosition() = post { placed = false; extraYaw = 0f }

    fun attachPreview(texture: SurfaceTexture, w: Int, h: Int) = post {
        detachPreviewNow()
        preview = window(texture, w, h, false)
        if (camTexture == null) tick()
    }

    /** Returns once the engine has let go of the surface, as TextureView requires. */
    fun detachPreview() = blocking { detachPreviewNow() }

    fun startEncoding(surface: Surface, w: Int, h: Int) = blocking { encoder = window(surface, w, h, true) }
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

    /** Renders a character on a transparent background, for cards and buttons. Blocks; call off the main thread. */
    fun thumbnail(pal: Effect.Character, size: Int): Bitmap? {
        val id = pal.id
        var bitmap: Bitmap? = null
        val source = pal.pack?.let { runCatching { models.get(it) }.getOrNull() ?: return null }
        blocking {
            bitmap = offscreen(size, size) {
            GLES20.glViewport(0, 0, size, size)
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            val view = FloatArray(16); val proj = FloatArray(16); val model = FloatArray(16)
            Matrix.setLookAtM(view, 0, .55f, .8f, 2.1f, 0f, if (id == "noodle") .56f else if (id == "alien") .54f else if (id == "car") .22f else .48f, 0f, 0f, 1f, 0f)
            Matrix.perspectiveM(proj, 0, if (id == "noodle" || id == "alien") 34f else if (id == "car") 27f else 31f, 1f, .1f, 10f)
            Matrix.setIdentityM(model, 0)
            if (source == null) {
                val c = buildCharacter(id)
                c.animate(if (id == "car") Anim.IDLE else Anim.WAVE, .2f, .35f, 0f)
                scene.prepare(c, model, view, proj); scene.draw()
            } else GlbRenderer(glbProgram, source).run {
                scene.prepareShadow(model, view, proj)
                animate(null, 0f, 0f, false); prepare(model, view, proj)
                scene.drawShadow(); draw(); release()
            }
            }
        }
        return bitmap
    }

    fun release() {
        handler.post {
            released = true
            handler.removeCallbacks(ticker)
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
        scene = SceneProgram(); glbProgram = GlbProgram(); background = BackgroundProgram()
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

    private fun window(native: Any, w: Int, h: Int, isEncoder: Boolean): Target? {
        val s = EGL14.eglCreateWindowSurface(display, config, native, intArrayOf(EGL14.EGL_NONE), 0)
        if (s == null || s == EGL14.EGL_NO_SURFACE) { Log.e("GlEngine", "No surface: ${EGL14.eglGetError()}"); return null }
        return Target(s, w, h, isEncoder)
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
        drawFrame()
    }

    private val view = FloatArray(16)
    private val proj = FloatArray(16)
    private val model = FloatArray(16)

    private fun drawFrame() {
        val targets = listOfNotNull(preview, encoder)
        if (targets.isEmpty()) return
        val now = System.nanoTime()
        val dt = ((now - lastFrame) / 1e9f).coerceIn(0f, .1f)
        lastFrame = now
        val clock = (now - epoch) / 1e9f
        val stage = stageColor

        val warp = if (stage == null) updateFace(dt) else null
        if (character != null || glb != null) {
            val aspect = targets[0].w.toFloat() / targets[0].h
            updateCamera(aspect, stage != null)
            val walk = updateMotion(dt, stage != null)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, posX, 0f, posZ)
            Matrix.rotateM(model, 0, yaw + extraYaw, 0f, 1f, 0f)
            val s = if (stage != null) 1f else .85f * scale
            Matrix.scaleM(model, 0, s, s, s)
            if (stage == null) checkInView()
            makeIdle()
            character?.let { c ->
                c.animate(anim, (now - animStart) / 1e9f, clock, walk, stride)
                scene.prepare(c, model, view, proj)
            }
            glb?.let { g ->
                g.animate(clip, walk, dt, restart); restart = false
                scene.prepareShadow(model, view, proj)
                g.prepare(model, view, proj)
            }
        }

        for (t in targets) {
            if (!EGL14.eglMakeCurrent(display, t.surface, t.surface, context)) continue
            render(t.w, t.h, stage, warp)
            if (t.isEncoder) EGLExt.eglPresentationTimeANDROID(display, t.surface, now)
            EGL14.eglSwapBuffers(display, t.surface)
        }
        capture?.let { done -> capture = null; offscreen(1080, 1920) { render(1080, 1920, stage, warp) }?.let(done) }
    }

    private fun render(w: Int, h: Int, stage: Long?, warp: WarpUniforms?) {
        GLES20.glViewport(0, 0, w, h)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (stage != null) background.drawStage(stage.toInt())
        else if (hasFrame) background.drawCamera(camTexId, camMatrix, camAspect, w.toFloat() / h, warp)
        if (character != null) scene.draw()
        glb?.let { scene.drawShadow(); it.draw() }
    }

    private fun offscreen(w: Int, h: Int, draw: () -> Unit): Bitmap? {
        val s = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0)
        if (s == null || s == EGL14.EGL_NO_SURFACE) return null
        EGL14.eglMakeCurrent(display, s, s, context)
        draw()
        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        makeIdle()
        EGL14.eglDestroySurface(display, s)
        val raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(buf) }
        return Bitmap.createBitmap(raw, 0, 0, w, h, android.graphics.Matrix().apply { postScale(1f, -1f) }, true)
    }

    private fun updateCamera(aspect: Float, stage: Boolean) {
        Matrix.perspectiveM(proj, 0, FOV, aspect, .05f, 40f)
        val r = rotation
        // Lying flat or pointing at the ceiling there is no floor ahead to stand on, so use a fixed view until the phone is held up.
        // How far the camera points up (+1) or down (-1); r[10] is the phone's own "towards you" axis in world space.
        val up = if (r == null) 0f else -r[10]
        val nowFlat = if (flat) up < -.74f || up > .3f else up < -.85f || up > .42f
        flat = nowFlat
        // The motion sensor starts a moment after the camera. Placing the character before it has settled would leave it
        // behind or beside the camera, so keep it in front until half a second after tracking starts.
        val nowTracking = r != null && !frontCamera && !flat && !stage
        if (nowTracking != tracking) { tracking = nowTracking; settleUntil = lastFrame + 500_000_000L; trackingSince = lastFrame; placed = false }
        if (lastFrame < settleUntil && hypot(joyX, joyY) < .08f) placed = false
        when {
            stage -> Matrix.setLookAtM(view, 0, 0f, .85f, 2.5f, 0f, .3f, 0f, 0f, 1f, 0f)
            r == null || frontCamera || flat -> Matrix.setLookAtM(view, 0, 0f, EYE, 0f, 0f, EYE - .75f, -2.2f, 0f, 1f, 0f)
            else -> {
                // Sensor world is Z-up, ours is Y-up. Then drop by eye height so y = 0 is the floor.
                Matrix.multiplyMM(view, 0, r, 0, Y_TO_Z_UP, 0)
                Matrix.translateM(view, 0, 0f, -EYE, 0f)
            }
        }
    }

    /** Motion sensors sometimes jump. Just after opening, a lost character is simply put back; later the screen offers to. */
    private fun checkInView() {
        val p = FloatArray(4); val q = FloatArray(4)
        Matrix.multiplyMV(p, 0, view, 0, floatArrayOf(posX, .42f * scale, posZ, 1f), 0)
        Matrix.multiplyMV(q, 0, proj, 0, p, 0)
        val now = q[3] > 0f && kotlin.math.abs(q[0]) < q[3] * 1.15f && kotlin.math.abs(q[1]) < q[3] * 1.15f
        if (!now && tracking && lastFrame - trackingSince < 4_000_000_000L && hypot(joyX, joyY) < .08f) { placed = false; return }
        if (now != inView) { inView = now; onInView?.invoke(now) }
    }

    /** Puts the character on the floor in front of the phone, then applies the joystick. Returns walk amount. */
    private fun updateMotion(dt: Float, stage: Boolean): Float {
        if (stage) { posX = 0f; posZ = 0f; yaw = 0f; return 0f }
        // Camera axes in world space are the rows of the view rotation.
        val fx = -view[2]; val fy = -view[6]; val fz = -view[10]
        var hx = fx; var hz = fz
        if (hypot(fx, fz) < .25f) { hx = view[1]; hz = view[9] } // looking straight down: use the top of the phone
        val hl = hypot(hx, hz).coerceAtLeast(1e-4f); hx /= hl; hz /= hl
        if (!placed) {
            val k = -.42f * tan(Math.toRadians(FOV / 2.0)).toFloat()
            val dx = fx + view[1] * k; val dy = fy + view[5] * k; val dz = fz + view[9] * k
            val along = dx * hx + dz * hz
            val dist = (if (dy < -.05f) EYE / -dy * along else 2.4f).coerceIn(.5f, 2.6f)
            posX = hx * dist; posZ = hz * dist
            yaw = Math.toDegrees(atan2(-posX, -posZ).toDouble()).toFloat()
            placed = true
        }
        val amount = min(1f, hypot(joyX, joyY))
        if (amount > .08f) {
            val mx = hx * joyY - hz * joyX; val mz = hz * joyY + hx * joyX
            val speed = if (amount > RUN_FROM) 2f else .9f
            stride += dt * if (amount > RUN_FROM) 15f else 8f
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
        private const val EYE = 1.25f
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
