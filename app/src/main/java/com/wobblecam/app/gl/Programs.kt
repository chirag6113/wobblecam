package com.wobblecam.app.gl

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

internal fun program(vertex: String, fragment: String): Int {
    fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "Shader: ${GLES20.glGetShaderInfoLog(s)}" }
        return s
    }
    val p = GLES20.glCreateProgram()
    GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vertex))
    GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fragment))
    GLES20.glBindAttribLocation(p, 0, "aPos"); GLES20.glBindAttribLocation(p, 1, "aNormal")
    GLES20.glLinkProgram(p)
    val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
    check(ok[0] != 0) { "Link: ${GLES20.glGetProgramInfoLog(p)}" }
    return p
}

/** Interleaved position + normal triangles. */
class Mesh(data: FloatArray) {
    val count = data.size / 6
    private val vbo = IntArray(1).also { GLES20.glGenBuffers(1, it, 0) }[0]
    init {
        val b = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data).apply { position(0) }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, b, GLES20.GL_STATIC_DRAW)
    }
    fun draw() {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glEnableVertexAttribArray(0); GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 24, 0)
        GLES20.glEnableVertexAttribArray(1); GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 24, 12)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
    }
}

/** Grid of [u] x [v] quads where [f] returns position + normal for each corner. */
private fun grid(u: Int, v: Int, f: (Float, Float) -> FloatArray): FloatArray {
    val out = ArrayList<Float>(u * v * 36)
    for (i in 0 until u) for (j in 0 until v) {
        val a = f(i / u.toFloat(), j / v.toFloat()); val b = f((i + 1) / u.toFloat(), j / v.toFloat())
        val c = f((i + 1) / u.toFloat(), (j + 1) / v.toFloat()); val d = f(i / u.toFloat(), (j + 1) / v.toFloat())
        for (p in arrayOf(a, b, c, a, c, d)) p.forEach { out.add(it) }
    }
    return out.toFloatArray()
}

/** e = 1 is a sphere; smaller values square it off into a soft-edged box. */
private fun superball(e: Float, u: Int, v: Int) = grid(u, v) { s, t ->
    fun pw(x: Float, k: Float) = sign(x) * abs(x).pow(k)
    val a = s * 2f * PI.toFloat(); val b = (t - .5f) * PI.toFloat()
    val cb = cos(b).coerceAtLeast(0f); val n = 2f - e
    val nx = pw(cb, n) * pw(sin(a), n); val ny = pw(sin(b), n); val nz = pw(cb, n) * pw(cos(a), n)
    val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
    floatArrayOf(pw(cb, e) * pw(sin(a), e), pw(sin(b), e), pw(cb, e) * pw(cos(a), e), nx / l, ny / l, nz / l)
}

/** Base radius 1 at y = 0, [top] radius at y = 1, with both ends closed. */
private fun frustum(top: Float, u: Int): FloatArray {
    val side = grid(u, 1) { s, t ->
        val a = s * 2f * PI.toFloat(); val r = 1f + (top - 1f) * t; val ny = 1f - top; val l = sqrt(1f + ny * ny)
        floatArrayOf(sin(a) * r, t, cos(a) * r, sin(a) / l, ny / l, cos(a) / l)
    }
    fun cap(y: Float, r: Float, n: Float) = grid(u, 1) { s, t -> val a = s * 2f * PI.toFloat(); floatArrayOf(sin(a) * r * t, y, cos(a) * r * t, 0f, n, 0f) }
    return side + cap(0f, 1f, -1f) + cap(1f, top, 1f)
}

class SceneProgram {
    private val prog = program(
        """
        uniform mat4 uMvp; uniform mat4 uModel; uniform mat4 uNormal; uniform mat4 uView;
        attribute vec3 aPos; attribute vec3 aNormal;
        varying vec3 vN; varying vec3 vE;
        void main() {
            vN = (uNormal * vec4(aNormal, 0.0)).xyz;
            vE = -(uView * uModel * vec4(aPos, 1.0)).xyz;
            vE = (vec4(vE, 0.0) * uView).xyz;
            gl_Position = uMvp * vec4(aPos, 1.0);
        }
        """.trimIndent(),
        """
        precision mediump float;
        uniform vec3 uColor; uniform float uGloss;
        varying vec3 vN; varying vec3 vE;
        void main() {
            vec3 n = normalize(vN); vec3 e = normalize(vE);
            vec3 l = normalize(vec3(0.45, 0.85, 0.5));
            float wrap = clamp(dot(n, l) * 0.6 + 0.4, 0.0, 1.0);
            vec3 ambient = mix(vec3(0.42, 0.38, 0.46), vec3(0.62, 0.66, 0.72), n.y * 0.5 + 0.5);
            float spec = pow(max(dot(n, normalize(l + e)), 0.0), 42.0) * uGloss;
            float rim = pow(1.0 - max(dot(n, e), 0.0), 3.0) * 0.22;
            gl_FragColor = vec4(uColor * (ambient + wrap * 0.62) + spec + rim * uColor, 1.0);
        }
        """.trimIndent(),
    )
    private val shadowProg = program(
        "uniform mat4 uMvp; attribute vec3 aPos; attribute vec3 aNormal; varying vec2 vP; void main() { vP = aPos.xz; gl_Position = uMvp * vec4(aPos + aNormal * 0.0, 1.0); }",
        "precision mediump float; uniform float uAlpha; varying vec2 vP; void main() { float d = clamp(1.0 - length(vP), 0.0, 1.0); gl_FragColor = vec4(0.0, 0.0, 0.0, d * d * uAlpha + d * uAlpha * 0.5); }",
    )
    private val uMvp = loc("uMvp"); private val uModel = loc("uModel"); private val uNormal = loc("uNormal")
    private val uView = loc("uView"); private val uColor = loc("uColor"); private val uGloss = loc("uGloss")
    private val sMvp = GLES20.glGetUniformLocation(shadowProg, "uMvp"); private val sAlpha = GLES20.glGetUniformLocation(shadowProg, "uAlpha")
    private fun loc(n: String) = GLES20.glGetUniformLocation(prog, n)

    private val meshes = mapOf(
        Shape.BALL to Mesh(superball(1f, 28, 18)), Shape.BOX to Mesh(superball(.32f, 32, 24)),
        Shape.TUBE to Mesh(frustum(1f, 28)), Shape.CONE to Mesh(frustum(.02f, 24)),
    )
    private val floor = Mesh(floatArrayOf(-1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f))

    private class Item(val shape: Shape, val color: FloatArray, val gloss: Float, val model: FloatArray, val mvp: FloatArray, val normal: FloatArray)
    private val items = ArrayList<Item>()
    private val view = FloatArray(16)
    private val shadowMvp = FloatArray(16)
    private var shadowAlpha = 0f

    /** Works out every matrix once; [draw] can then run for the preview and the encoder. */
    fun prepare(c: Character, model: FloatArray, view: FloatArray, proj: FloatArray) {
        items.clear()
        view.copyInto(this.view)
        val vp = FloatArray(16); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        visit(c.root, model, vp)
        prepareShadow(model, view, proj, c.root.pose.ty.coerceAtLeast(0f), c.root.pose.tx)
    }

    fun prepareShadow(model: FloatArray, view: FloatArray, proj: FloatArray, lift: Float = 0f, x: Float = 0f) {
        val vp = FloatArray(16); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        val size = .42f * (1f - lift * .4f).coerceAtLeast(.3f)
        val m = model.copyOf(); Matrix.translateM(m, 0, x, .004f, 0f); Matrix.scaleM(m, 0, size, 1f, size)
        Matrix.multiplyMM(shadowMvp, 0, vp, 0, m, 0)
        shadowAlpha = .5f * (1f - lift * .7f).coerceAtLeast(.15f)
    }

    private fun visit(j: Joint, parent: FloatArray, vp: FloatArray) {
        val p = j.pose; val m = parent.copyOf()
        Matrix.translateM(m, 0, j.x + p.tx, j.y + p.ty, j.z)
        val pivot = if (j.name == "root") .42f else 0f // flips turn around the middle, not the feet
        if (pivot != 0f) Matrix.translateM(m, 0, 0f, pivot, 0f)
        if (p.ry != 0f) Matrix.rotateM(m, 0, p.ry, 0f, 1f, 0f)
        if (p.rx != 0f) Matrix.rotateM(m, 0, p.rx, 1f, 0f, 0f)
        if (p.rz != 0f) Matrix.rotateM(m, 0, p.rz, 0f, 0f, 1f)
        if (pivot != 0f) Matrix.translateM(m, 0, 0f, -pivot, 0f)
        if (p.sy != 1f) { val w = 1f / sqrt(p.sy); Matrix.scaleM(m, 0, w, p.sy, w) }
        for (part in j.parts) {
            val w = m.copyOf()
            Matrix.translateM(w, 0, part.x, part.y, part.z)
            if (part.rz != 0f) Matrix.rotateM(w, 0, part.rz, 0f, 0f, 1f)
            if (part.rx != 0f) Matrix.rotateM(w, 0, part.rx, 1f, 0f, 0f)
            Matrix.scaleM(w, 0, part.sx, part.sy, part.sz)
            val mvp = FloatArray(16); Matrix.multiplyMM(mvp, 0, vp, 0, w, 0)
            val inv = FloatArray(16); val normal = FloatArray(16)
            Matrix.invertM(inv, 0, w, 0); Matrix.transposeM(normal, 0, inv, 0)
            // Keep normals in a range mediump can handle.
            val k = minOf(part.sx, part.sy, part.sz); for (i in 0..11) normal[i] *= k
            items += Item(part.shape, FloatArray(3).also { rgb(part.color, it) }, part.gloss, w, mvp, normal)
        }
        j.kids.forEach { visit(it, m, vp) }
    }

    fun drawShadow() {
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(shadowProg)
        GLES20.glUniformMatrix4fv(sMvp, 1, false, shadowMvp, 0); GLES20.glUniform1f(sAlpha, shadowAlpha)
        floor.draw()
        GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_BLEND)
    }

    fun draw() {
        drawShadow()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(prog)
        GLES20.glUniformMatrix4fv(uView, 1, false, view, 0)
        for (i in items) {
            GLES20.glUniformMatrix4fv(uMvp, 1, false, i.mvp, 0); GLES20.glUniformMatrix4fv(uModel, 1, false, i.model, 0)
            GLES20.glUniformMatrix4fv(uNormal, 1, false, i.normal, 0)
            GLES20.glUniform3fv(uColor, 1, i.color, 0); GLES20.glUniform1f(uGloss, i.gloss)
            meshes.getValue(i.shape).draw()
        }
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
    }
}

/** Full-screen backdrop: the camera image with face warps, or a plain coloured stage. */
class BackgroundProgram {
    private val vertex = "attribute vec3 aPos; attribute vec3 aNormal; varying vec2 vUv; void main() { vUv = aPos.xy * 0.5 + 0.5; gl_Position = vec4(aPos + aNormal * 0.0, 1.0); }"
    private val camera = program(
        vertex,
        """
        #extension GL_OES_EGL_image_external : require
        precision highp float;
        uniform samplerExternalOES uTexture; uniform mat4 uTex; uniform vec2 uCrop; uniform float uAspect;
        uniform vec4 uWarp[5]; uniform vec4 uCenter; uniform vec4 uTint;
        varying vec2 vUv;
        void main() {
            vec2 p = vUv;
            for (int i = 0; i < 5; i++) {
                vec4 w = uWarp[i];
                if (w.z > 0.0) {
                    vec2 d = p - w.xy;
                    float r = length(d * vec2(uAspect, 1.0)) / w.z;
                    if (r < 1.0) { float k = 1.0 - r * r; p = w.xy + d * (1.0 - w.w * k * k); }
                }
            }
            if (uCenter.w != 0.0 && uCenter.z > 0.0) {
                vec2 d = (p - uCenter.xy) * vec2(uAspect, 1.0);
                float r = length(d) / uCenter.z;
                if (r < 1.0) {
                    float a = uCenter.w * (1.0 - r) * (1.0 - r); float s = sin(a); float c = cos(a);
                    p = uCenter.xy + vec2(d.x * c - d.y * s, d.x * s + d.y * c) / vec2(uAspect, 1.0);
                }
            }
            vec2 uv = (clamp(p, 0.0, 1.0) - 0.5) * uCrop + 0.5;
            vec3 c = texture2D(uTexture, (uTex * vec4(uv, 0.0, 1.0)).xy).rgb;
            if (uTint.a > 0.0) {
                vec2 d = (p - uCenter.xy) * vec2(uAspect * 1.3, 1.0);
                float m = 1.0 - smoothstep(0.7, 1.0, length(d) / max(uCenter.z, 0.001));
                float g = dot(c, vec3(0.3, 0.59, 0.11));
                c = mix(c, uTint.rgb * (g * 1.35 + 0.05), m * uTint.a);
            }
            gl_FragColor = vec4(c, 1.0);
        }
        """.trimIndent(),
    )
    private val stage = program(
        vertex,
        """
        precision mediump float;
        uniform vec3 uColor; varying vec2 vUv;
        void main() {
            float floorMask = smoothstep(0.32, 0.30, vUv.y);
            float glow = 1.0 - smoothstep(0.0, 0.75, length((vUv - vec2(0.5, 0.5)) * vec2(0.8, 1.0)));
            vec3 c = mix(uColor * 0.62, uColor, glow);
            gl_FragColor = vec4(mix(c, uColor * 0.78, floorMask * 0.7), 1.0);
        }
        """.trimIndent(),
    )
    private val quad = Mesh(floatArrayOf(-1f, -1f, 0f, 0f, 0f, 0f, 1f, -1f, 0f, 0f, 0f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, -1f, -1f, 0f, 0f, 0f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, -1f, 1f, 0f, 0f, 0f, 0f))
    private val none = WarpUniforms()
    private fun c(n: String) = GLES20.glGetUniformLocation(camera, n)
    private val uTex = c("uTex"); private val uCrop = c("uCrop"); private val uAspect = c("uAspect")
    private val uWarp = c("uWarp"); private val uCenter = c("uCenter"); private val uTint = c("uTint")

    fun drawCamera(texture: Int, matrix: FloatArray, sourceAspect: Float, targetAspect: Float, warp: WarpUniforms?) {
        val w = warp ?: none
        GLES20.glUseProgram(camera)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glUniformMatrix4fv(uTex, 1, false, matrix, 0)
        if (targetAspect < sourceAspect) GLES20.glUniform2f(uCrop, targetAspect / sourceAspect, 1f) else GLES20.glUniform2f(uCrop, 1f, sourceAspect / targetAspect)
        GLES20.glUniform1f(uAspect, targetAspect)
        GLES20.glUniform4fv(uWarp, 5, w.warps, 0); GLES20.glUniform4fv(uCenter, 1, w.center, 0); GLES20.glUniform4fv(uTint, 1, w.tint, 0)
        quad.draw()
    }

    fun drawStage(color: Int) {
        val c = FloatArray(3); rgb(color, c)
        GLES20.glUseProgram(stage)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(stage, "uColor"), 1, c, 0)
        quad.draw()
    }
}
