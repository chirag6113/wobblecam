package com.wobblecam.app.gl

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import com.wobblecam.app.CharacterPackage
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Everything slow about a model, done away from the drawing thread. */
class LoadedGlb(val pack: CharacterPackage, val glb: Glb, val pictures: List<Bitmap?>, val fit: FloatArray, /** Height on screen, after fitting. */ val tall: Float, /** How far it reaches from the middle to either side, after fitting. */ val reach: Float) {
    companion object {
        fun load(pack: CharacterPackage): LoadedGlb {
            val glb = Glb.parse(pack.readModel())
            val used = glb.meshes.flatten().map { it.material.image }.toSet()
            val pictures = glb.images.mapIndexed { i, b -> if (i in used) decode(b) else null }
            val pose = GlbPose(glb).apply { update(pack.clip(glb, pack.idle), 0f) }
            val b = glb.bounds(pose); val fit = fit(b, pack.height, pack.yaw)
            return LoadedGlb(pack, glb, pictures, fit, (b[4] - b[1]) * fit[5], (b[3] - b[0]) / 2 * kotlin.math.hypot(fit[0], fit[2]))
        }

        /** Scales the model to [height], centres it and puts its lowest point on the floor. */
        private fun fit(b: FloatArray, height: Float, yaw: Float): FloatArray {
            val m = FloatArray(16); Matrix.setIdentityM(m, 0)
            Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f)
            // Long, low models (cars, animals) are limited by their length so they stay a sensible size.
            val s = height / maxOf(b[4] - b[1], (b[3] - b[0]) / 1.1f, (b[5] - b[2]) / 1.3f)
            Matrix.scaleM(m, 0, s, s, s)
            Matrix.translateM(m, 0, -(b[0] + b[3]) / 2, -b[1], -(b[2] + b[5]) / 2)
            return m
        }

        private fun decode(bytes: ByteArray): Bitmap? {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
            var shrink = 1; while (maxOf(size.outWidth, size.outHeight) / shrink > 1024) shrink *= 2
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = shrink; inPremultiplied = false })
        }
    }
}

class GlbProgram {
    // Bone matrices travel in a texture, so a skeleton of any size works on every ES 3 phone.
    val id = program(
        """
        #version 300 es
        precision highp float;
        precision highp sampler2D;
        uniform mat4 uVp; uniform mat4 uModel; uniform vec3 uEye; uniform bool uSkinned; uniform sampler2D uBones;
        layout(location = 0) in vec3 aPos; layout(location = 1) in vec3 aNormal; layout(location = 2) in vec2 aUv;
        layout(location = 3) in vec4 aColor; layout(location = 4) in vec4 aJoints; layout(location = 5) in vec4 aWeights;
        out vec3 vN; out vec3 vE; out vec2 vUv; out vec4 vColor;
        mat4 bone(float j) { int i = int(j + 0.5) * 4; return mat4(texelFetch(uBones, ivec2(i, 0), 0), texelFetch(uBones, ivec2(i + 1, 0), 0), texelFetch(uBones, ivec2(i + 2, 0), 0), texelFetch(uBones, ivec2(i + 3, 0), 0)); }
        void main() {
            mat4 m = uModel;
            if (uSkinned) m = uModel * (bone(aJoints.x) * aWeights.x + bone(aJoints.y) * aWeights.y + bone(aJoints.z) * aWeights.z + bone(aJoints.w) * aWeights.w);
            vec4 p = m * vec4(aPos, 1.0);
            vN = transpose(inverse(mat3(m))) * aNormal; vE = uEye - p.xyz; vUv = aUv; vColor = aColor;
            gl_Position = uVp * p;
        }
        """.trimIndent(),
        """
        #version 300 es
        precision highp float;
        uniform sampler2D uTexture; uniform bool uTextured; uniform vec4 uColor; uniform float uGloss; uniform float uCutoff; uniform bool uBlend;
        in vec3 vN; in vec3 vE; in vec2 vUv; in vec4 vColor; out vec4 color;
        void main() {
            vec4 c = uColor * vColor;
            if (uTextured) c *= texture(uTexture, vUv);
            if (c.a < uCutoff) discard;
            vec3 n = normalize(vN); vec3 e = normalize(vE);
            if (!gl_FrontFacing) n = -n;
            vec3 l = normalize(vec3(0.45, 0.85, 0.5));
            float wrap = clamp(dot(n, l) * 0.6 + 0.4, 0.0, 1.0);
            vec3 ambient = mix(vec3(0.55, 0.51, 0.57), vec3(0.67, 0.69, 0.73), n.y * 0.5 + 0.5);
            float spec = pow(max(dot(n, normalize(l + e)), 0.0), 42.0) * uGloss;
            float rim = pow(1.0 - max(dot(n, e), 0.0), 3.0) * 0.18;
            color = vec4(c.rgb * (ambient + wrap * 0.52 + rim) + spec, uBlend ? c.a : 1.0);
        }
        """.trimIndent(),
    )
    private val names = HashMap<String, Int>()
    fun u(name: String) = names.getOrPut(name) { GLES30.glGetUniformLocation(id, name) }
}

/** A loaded model on the GPU. Create, use and [release] on the GL thread. */
class GlbRenderer(private val program: GlbProgram, val source: LoadedGlb) {
    private val glb = source.glb
    private val pack = source.pack
    private val pose = GlbPose(glb)
    /** Wide groups need a wider shadow than one character. Cars keep the usual one. */
    val shadowSize = if (source.tall < .6f) .42f else maxOf(.42f, source.reach * 1.2f)
    private class Part(val vao: Int, val buffers: IntArray, val count: Int, val material: GlbMaterial)
    private val meshes = glb.meshes.map { m -> m.map(::upload) }
    private val textures = source.pictures.map { it?.let(::texture) ?: 0 }
    private val bones = glb.skins.map { boneTexture(it.joints.size) }
    private val boneData = glb.skins.map { FloatArray(it.joints.size * 16) }
    private val base = FloatArray(16)
    private val vp = FloatArray(16)
    private val eye = FloatArray(3)
    private val idle = pack.clip(glb, pack.idle)
    private val walkClip = pack.clip(glb, pack.walk)
    private val runClip = pack.clip(glb, pack.run)

    /** The joystick wins over a move; [restart] plays the move from its beginning. */
    fun animate(clip: String?, walk: Float, dt: Float, restart: Boolean) {
        val going = if (walk > RUN_FROM) runClip ?: walkClip else if (walk > .05f) walkClip ?: runClip else null
        if (going != null) pose.update(going, dt, travelling = true) else pose.update(pack.clip(glb, clip) ?: idle, dt, restart = restart && clip != null)
    }

    fun prepare(model: FloatArray, view: FloatArray, proj: FloatArray) {
        Matrix.multiplyMM(base, 0, model, 0, source.fit, 0)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        for (i in 0..2) eye[i] = -(view[i * 4] * view[12] + view[i * 4 + 1] * view[13] + view[i * 4 + 2] * view[14])
        glb.skins.forEachIndexed { i, s ->
            val data = ByteBuffer.allocateDirect(boneData[i].size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(pose.jointMatrices(s, boneData[i])).apply { position(0) }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bones[i])
            GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, s.joints.size * 4, 1, GLES30.GL_RGBA, GLES30.GL_FLOAT, data)
        }
    }

    fun draw(lying: Boolean = false) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glUseProgram(program.id)
        GLES30.glUniformMatrix4fv(program.u("uVp"), 1, false, if (lying) layDown(vp) else vp, 0); GLES30.glUniform3fv(program.u("uEye"), 1, eye, 0)
        GLES30.glUniform1i(program.u("uTexture"), 0); GLES30.glUniform1i(program.u("uBones"), 1)
        pass(blend = false)
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glDepthMask(false)
        pass(blend = true)
        GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glBindVertexArray(0); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    private fun pass(blend: Boolean) = glb.nodes.forEachIndexed { n, node ->
        if (node.mesh < 0 || !pose.used[n]) return@forEachIndexed
        for (p in meshes[node.mesh]) {
            val m = p.material
            if (m.blend != blend) continue
            val skinned = node.skin >= 0
            val model = if (skinned) base else FloatArray(16).also { Matrix.multiplyMM(it, 0, base, 0, pose.world, n * 16) }
            GLES30.glUniformMatrix4fv(program.u("uModel"), 1, false, model, 0)
            GLES30.glUniform1i(program.u("uSkinned"), if (skinned) 1 else 0)
            if (skinned) { GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bones[node.skin]) }
            val texture = textures.getOrElse(m.image) { 0 }
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
            GLES30.glUniform1i(program.u("uTextured"), if (texture != 0) 1 else 0)
            GLES30.glUniform4fv(program.u("uColor"), 1, m.color, 0); GLES30.glUniform1f(program.u("uGloss"), m.gloss)
            GLES30.glUniform1f(program.u("uCutoff"), m.cutoff); GLES30.glUniform1i(program.u("uBlend"), if (blend) 1 else 0)
            if (m.doubleSided) GLES30.glDisable(GLES30.GL_CULL_FACE) else GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glBindVertexArray(p.vao)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, p.count, GLES30.GL_UNSIGNED_INT, 0)
        }
    }

    fun release() {
        meshes.flatten().forEach { GLES30.glDeleteVertexArrays(1, intArrayOf(it.vao), 0); GLES30.glDeleteBuffers(2, it.buffers, 0) }
        val all = (textures.filter { it != 0 } + bones).toIntArray(); GLES30.glDeleteTextures(all.size, all, 0)
    }

    private fun upload(p: GlbPrimitive): Part {
        val vao = IntArray(1); GLES30.glGenVertexArrays(1, vao, 0); GLES30.glBindVertexArray(vao[0])
        val b = IntArray(2); GLES30.glGenBuffers(2, b, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, b[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, p.vertices.size * 4, ByteBuffer.allocateDirect(p.vertices.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(p.vertices).apply { position(0) }, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, b[1])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, p.indices.size * 4, ByteBuffer.allocateDirect(p.indices.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer().put(p.indices).apply { position(0) }, GLES30.GL_STATIC_DRAW)
        var at = 0
        intArrayOf(3, 3, 2, 4, 4, 4).forEachIndexed { i, n -> GLES30.glEnableVertexAttribArray(i); GLES30.glVertexAttribPointer(i, n, GLES30.GL_FLOAT, false, Glb.STRIDE * 4, at * 4); at += n }
        GLES30.glBindVertexArray(0)
        return Part(vao[0], b, p.indices.size, p.material)
    }

    private fun texture(picture: Bitmap): Int {
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, picture, 0); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        return t[0]
    }

    private fun boneTexture(joints: Int): Int {
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0])
        for (p in intArrayOf(GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_TEXTURE_MAG_FILTER)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, p, GLES30.GL_NEAREST)
        GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_RGBA32F, joints * 4, 1)
        return t[0]
    }
}
