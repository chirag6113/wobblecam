package com.wobblecam.app.gl

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder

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

/** A soft round shadow under the character. */
class ShadowProgram {
    private val id = program(
        "uniform mat4 uMvp; attribute vec3 aPos; attribute vec3 aNormal; varying vec2 vP; void main() { vP = aPos.xz; gl_Position = uMvp * vec4(aPos + aNormal * 0.0, 1.0); }",
        "precision mediump float; uniform float uShow; varying vec2 vP; void main() { float d = clamp(1.0 - length(vP), 0.0, 1.0); gl_FragColor = vec4(0.0, 0.0, 0.0, (d * d * 0.5 + d * 0.25) * uShow); }",
    )
    private val uMvp = GLES20.glGetUniformLocation(id, "uMvp")
    private val uShow = GLES20.glGetUniformLocation(id, "uShow")
    /** 0 to 1. Seen from the side a flat shadow is only a dark line, so it fades out before that. */
    var show = 1f
    private val floor = Mesh(floatArrayOf(-1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f))
    private val mvp = FloatArray(16)

    /** Works out the matrix once; [draw] can then run for the preview and the encoder. */
    fun prepare(model: FloatArray, view: FloatArray, proj: FloatArray, size: Float = .42f) {
        val vp = FloatArray(16); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        val m = model.copyOf(); Matrix.translateM(m, 0, 0f, .004f, 0f); Matrix.scaleM(m, 0, size, 1f, size)
        Matrix.multiplyMM(mvp, 0, vp, 0, m, 0)
    }

    fun draw(lying: Boolean = false) {
        if (show <= 0f) return
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(id); GLES20.glUniform1f(uShow, show); GLES20.glUniformMatrix4fv(uMvp, 1, false, if (lying) layDown(mvp) else mvp, 0)
        floor.draw()
        GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_BLEND)
    }
}

/** The same view a quarter turn anticlockwise on the screen: x becomes y, y becomes -x. */
internal fun layDown(m: FloatArray) = m.copyOf().also { for (c in 0..3) { it[c * 4] = -m[c * 4 + 1]; it[c * 4 + 1] = m[c * 4] } }

/** Full-screen backdrop: the camera image with face warps, or a plain coloured stage. */
class BackgroundProgram {
    private val vertex = "attribute vec3 aPos; attribute vec3 aNormal; uniform float uLying; varying vec2 vUv; void main() { vUv = aPos.xy * 0.5 + 0.5; vec3 p = aPos + aNormal * 0.0; gl_Position = vec4(mix(p.xy, vec2(-p.y, p.x), uLying), p.z, 1.0); }"
    /** The same picture and face effects for the live camera and, as an ordinary texture, for a photo. */
    private val look = """
        #extension GL_OES_EGL_image_external : require
        precision highp float;
        uniform samplerExternalOES uTexture; uniform mat4 uTex; uniform vec2 uCrop; uniform mat2 uTurn; uniform float uAspect;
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
            vec2 uv = uTurn * ((clamp(p, 0.0, 1.0) - 0.5) * uCrop) + 0.5;
            vec3 c = texture2D(uTexture, (uTex * vec4(uv, 0.0, 1.0)).xy).rgb;
            if (uTint.a > 0.0) {
                vec2 d = (p - uCenter.xy) * vec2(uAspect * 1.3, 1.0);
                float m = 1.0 - smoothstep(0.7, 1.0, length(d) / max(uCenter.z, 0.001));
                float g = dot(c, vec3(0.3, 0.59, 0.11));
                c = mix(c, uTint.rgb * (g * 1.35 + 0.05), m * uTint.a);
            }
            gl_FragColor = vec4(c, 1.0);
        }
        """.trimIndent()
    private val camera = program(vertex, look)
    private val photo = program(vertex, look.replace("#extension GL_OES_EGL_image_external : require\n", "").replace("samplerExternalOES", "sampler2D"))
    private val stage = program(
        vertex,
        """
        precision mediump float;
        uniform vec3 uColor; uniform vec4 uRug; varying vec2 vUv;
        void main() {
            // A plain wall and floor, with a round rug where the feet are. uRug: height of its middle, half its width, aspect, middle.
            vec2 d = vec2((vUv.x - uRug.w) * uRug.z, (vUv.y - uRug.x) * 3.3) / uRug.y;
            float r = length(d); float e = 0.012;
            vec3 c = mix(uColor * 0.9, uColor, smoothstep(0.0, 0.004, vUv.y - uRug.x - uRug.y * 0.42));
            c = mix(c, mix(uColor, vec3(1.0), 0.42), 1.0 - smoothstep(1.0 - e, 1.0 + e, r));
            c = mix(c, mix(uColor, vec3(1.0), 0.14), 1.0 - smoothstep(0.84 - e, 0.84 + e, r));
            gl_FragColor = vec4(c, 1.0);
        }
        """.trimIndent(),
    )
    private val quad = Mesh(floatArrayOf(-1f, -1f, 0f, 0f, 0f, 0f, 1f, -1f, 0f, 0f, 0f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, -1f, -1f, 0f, 0f, 0f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, -1f, 1f, 0f, 0f, 0f, 0f))
    private val none = WarpUniforms()
    /** Quarter turns of the picture, anticlockwise. */
    private val TURNS = arrayOf(floatArrayOf(1f, 0f, 0f, 1f), floatArrayOf(0f, 1f, -1f, 0f), floatArrayOf(-1f, 0f, 0f, -1f), floatArrayOf(0f, -1f, 1f, 0f))
    private class Places(id: Int) {
        private val at = HashMap<String, Int>(); private val program = id
        operator fun get(n: String) = at.getOrPut(n) { GLES20.glGetUniformLocation(program, n) }
    }
    private val cameraAt = Places(camera); private val photoAt = Places(photo)

    fun drawCamera(texture: Int, matrix: FloatArray, sourceAspect: Float, targetAspect: Float, warp: WarpUniforms?, turn: Int = 0, photo: Boolean = false, lying: Boolean = false) {
        val w = warp ?: none; val u = if (photo) photoAt else cameraAt
        GLES20.glUseProgram(if (photo) this.photo else camera)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(if (photo) GLES20.GL_TEXTURE_2D else GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glUniformMatrix4fv(u["uTex"], 1, false, matrix, 0)
        if (targetAspect < sourceAspect) GLES20.glUniform2f(u["uCrop"], targetAspect / sourceAspect, 1f) else GLES20.glUniform2f(u["uCrop"], 1f, sourceAspect / targetAspect)
        GLES20.glUniform1f(u["uAspect"], targetAspect); GLES20.glUniform1f(u["uLying"], if (lying) 1f else 0f)
        GLES20.glUniformMatrix2fv(u["uTurn"], 1, false, TURNS[turn], 0)
        GLES20.glUniform4fv(u["uWarp"], 5, w.warps, 0); GLES20.glUniform4fv(u["uCenter"], 1, w.center, 0); GLES20.glUniform4fv(u["uTint"], 1, w.tint, 0)
        quad.draw()
    }

    fun drawStage(color: Int, aspect: Float, rugY: Float, rugHalf: Float, middle: Float) {
        val c = FloatArray(3); rgb(color, c)
        GLES20.glUseProgram(stage)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(stage, "uColor"), 1, c, 0)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(stage, "uRug"), rugY, rugHalf, aspect, middle)
        quad.draw()
    }
}
