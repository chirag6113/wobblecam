package com.wobblecam.app.gl

import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** The file is not a model this app can show. The message is written for the person who picked it. */
class GlbException(message: String) : Exception(message)

class GlbNode(val name: String, val mesh: Int, val skin: Int, val kids: IntArray, val t: FloatArray, val r: FloatArray, val s: FloatArray)
class GlbSkin(val joints: IntArray, val inverseBind: Array<FloatArray>)
class GlbMaterial(val color: FloatArray, val image: Int, val blend: Boolean, val cutoff: Float, val doubleSided: Boolean, val gloss: Float)
/** Vertices are [STRIDE] floats: position 3, normal 3, uv 2, color 4, joints 4, weights 4. */
class GlbPrimitive(val vertices: FloatArray, val indices: IntArray, val material: GlbMaterial)

class GlbChannel(val node: Int, val path: Char, val times: FloatArray, val values: FloatArray, val step: Boolean, val cubic: Boolean)
class GlbClip(val name: String, val seconds: Float, val channels: List<GlbChannel>)

/** A parsed binary glTF 2.0 file: meshes, skeleton and animation clips. Plain data, no OpenGL. */
class Glb(
    val nodes: List<GlbNode>, val roots: IntArray, val meshes: List<List<GlbPrimitive>>, val skins: List<GlbSkin>,
    val clips: List<GlbClip>, val images: List<ByteArray>,
) {
    /** Lowest and highest corner of the model in its first idle frame, so it can be scaled and stood on the floor. */
    fun bounds(pose: GlbPose): FloatArray {
        val b = floatArrayOf(1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f)
        nodes.forEachIndexed { n, node ->
            if (node.mesh < 0 || !pose.used[n]) return@forEachIndexed
            val skin = skins.getOrNull(node.skin)
            val mats = skin?.let { pose.jointMatrices(it) }
            for (p in meshes[node.mesh]) for (v in p.vertices.indices step STRIDE) {
                for (axis in 0..2) {
                    var sum = 0f
                    fun add(m: FloatArray, o: Int, w: Float) { sum += w * (m[o + axis] * p.vertices[v] + m[o + 4 + axis] * p.vertices[v + 1] + m[o + 8 + axis] * p.vertices[v + 2] + m[o + 12 + axis]) }
                    if (mats == null) add(pose.world, n * 16, 1f)
                    else for (k in 0..3) { val w = p.vertices[v + 16 + k]; if (w > 0f) add(mats, p.vertices[v + 12 + k].toInt() * 16, w) }
                    b[axis] = minOf(b[axis], sum); b[axis + 3] = maxOf(b[axis + 3], sum)
                }
            }
        }
        if (b[4] - b[1] < 1e-5f) throw GlbException("This model is empty or flat.")
        return b
    }

    companion object {
        const val STRIDE = 20
        private const val MAX_VERTICES = 300_000
        private val SUPPORTED = setOf("KHR_materials_unlit", "KHR_texture_transform", "KHR_materials_emissive_strength", "KHR_materials_specular", "KHR_materials_ior", "KHR_mesh_quantization")

        fun parse(bytes: ByteArray): Glb = try { Parser(bytes).read() }
        catch (e: GlbException) { throw e }
        catch (e: Exception) { throw GlbException("This GLB file is damaged or incomplete.") }
        catch (e: OutOfMemoryError) { throw GlbException("This model is too big for the phone.") }

        private fun srgb(v: Float) = v.coerceIn(0f, 1f).pow(1 / 2.2f)
    }

    private class Parser(bytes: ByteArray) {
        private val file = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        private val json: JSONObject
        private val binStart: Int
        private val binSize: Int

        init {
            if (bytes.size < 20 || file.getInt(0) != 0x46546C67) throw GlbException("This is not a GLB file.")
            if (file.getInt(4) != 2) throw GlbException("Only glTF 2.0 models work.")
            val jsonSize = file.getInt(12)
            json = JSONObject(String(bytes, 20, jsonSize, Charsets.UTF_8))
            val at = 20 + jsonSize
            binStart = at + 8; binSize = if (at + 8 <= bytes.size) file.getInt(at) else 0
        }

        private fun list(name: String): JSONArray = json.optJSONArray(name) ?: JSONArray()
        private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
        private fun JSONObject.floats(name: String, default: FloatArray) = optJSONArray(name)?.let { a -> FloatArray(a.length()) { a.getDouble(it).toFloat() } } ?: default
        private fun JSONObject.ints(name: String) = optJSONArray(name)?.let { a -> IntArray(a.length()) { a.getInt(it) } } ?: IntArray(0)

        fun read(): Glb {
            json.optJSONArray("extensionsRequired")?.let { a ->
                for (i in 0 until a.length()) if (a.getString(i) !in SUPPORTED) throw GlbException("This model uses ${a.getString(i)}, which isn't supported. Export it again without mesh or texture compression.")
            }
            val images = list("images").objects().map { im ->
                if (!im.has("bufferView")) throw GlbException("This model's pictures are in separate files. Export it as a single GLB.")
                val v = list("bufferViews").getJSONObject(im.getInt("bufferView")); val start = binStart + v.optInt("byteOffset")
                file.array().copyOfRange(start, start + v.getInt("byteLength"))
            }
            val materials = list("materials").objects().map(::material)
            val plain = GlbMaterial(floatArrayOf(1f, 1f, 1f, 1f), -1, false, 0f, true, .2f)
            var total = 0
            val meshes = list("meshes").objects().map { m ->
                m.getJSONArray("primitives").objects().filter { it.optInt("mode", 4) == 4 }.map { p ->
                    primitive(p, materials.getOrElse(p.optInt("material", -1)) { plain }).also { total += it.vertices.size / STRIDE }
                }
            }
            if (total == 0) throw GlbException("This file has no 3D shape in it.")
            if (total > MAX_VERTICES) throw GlbException("This model has $total points. The limit is $MAX_VERTICES, so simplify it first.")
            val nodes = list("nodes").objects().map(::node)
            val scene = list("scenes").optJSONObject(json.optInt("scene"))
            val roots = scene?.ints("nodes") ?: nodes.indices.minus(nodes.flatMap { it.kids.toList() }.toSet()).toIntArray()
            val skins = list("skins").objects().map { s ->
                val joints = s.ints("joints")
                if (joints.size > 256) throw GlbException("This model has ${joints.size} bones. The limit is 256.")
                val inv = if (s.has("inverseBindMatrices")) accessor(s.getInt("inverseBindMatrices")) else null
                GlbSkin(joints, Array(joints.size) { i -> inv?.copyOfRange(i * 16, i * 16 + 16) ?: FloatArray(16) { k -> if (k % 5 == 0) 1f else 0f } })
            }
            return Glb(nodes, roots, meshes, skins, list("animations").objects().mapIndexed(::clip), images)
        }

        private fun material(m: JSONObject): GlbMaterial {
            val pbr = m.optJSONObject("pbrMetallicRoughness") ?: JSONObject()
            val c = pbr.floats("baseColorFactor", floatArrayOf(1f, 1f, 1f, 1f))
            val texture = pbr.optJSONObject("baseColorTexture")?.getInt("index") ?: -1
            val alpha = m.optString("alphaMode", "OPAQUE")
            return GlbMaterial(
                floatArrayOf(srgb(c[0]), srgb(c[1]), srgb(c[2]), c[3]), if (texture < 0) -1 else list("textures").getJSONObject(texture).optInt("source", -1),
                alpha == "BLEND", if (alpha == "MASK") m.optDouble("alphaCutoff", .5).toFloat() else 0f, m.optBoolean("doubleSided"),
                (1f - pbr.optDouble("roughnessFactor", 1.0).toFloat()).coerceIn(.08f, .9f),
            )
        }

        private fun node(n: JSONObject): GlbNode {
            var t = n.floats("translation", floatArrayOf(0f, 0f, 0f)); var r = n.floats("rotation", floatArrayOf(0f, 0f, 0f, 1f)); var s = n.floats("scale", floatArrayOf(1f, 1f, 1f))
            if (n.has("matrix")) {
                val m = n.floats("matrix", FloatArray(16))
                t = floatArrayOf(m[12], m[13], m[14])
                s = FloatArray(3) { sqrt(m[it * 4] * m[it * 4] + m[it * 4 + 1] * m[it * 4 + 1] + m[it * 4 + 2] * m[it * 4 + 2]) }
                val det = m[0] * (m[5] * m[10] - m[6] * m[9]) - m[4] * (m[1] * m[10] - m[2] * m[9]) + m[8] * (m[1] * m[6] - m[2] * m[5])
                if (det < 0) s[0] = -s[0]
                r = Quat.fromColumns(FloatArray(9) { m[it / 3 * 4 + it % 3] / s[it / 3].let { v -> if (abs(v) < 1e-9f) 1f else v } })
            }
            return GlbNode(n.optString("name"), n.optInt("mesh", -1), n.optInt("skin", -1), n.ints("children"), t, r, s)
        }

        private fun clip(index: Int, a: JSONObject): GlbClip {
            val samplers = a.getJSONArray("samplers")
            var end = 0f
            val channels = a.getJSONArray("channels").objects().mapNotNull { c ->
                val target = c.getJSONObject("target"); val path = target.getString("path")
                if (!target.has("node") || path == "weights") return@mapNotNull null
                val s = samplers.getJSONObject(c.getInt("sampler")); val times = accessor(s.getInt("input"))
                if (times.isEmpty()) return@mapNotNull null
                end = maxOf(end, times.last()); val mode = s.optString("interpolation", "LINEAR")
                GlbChannel(target.getInt("node"), path[0], times, accessor(s.getInt("output")), mode == "STEP", mode == "CUBICSPLINE")
            }
            return GlbClip(a.optString("name").ifBlank { "Move ${index + 1}" }, end.coerceAtLeast(.05f), channels)
        }

        private fun primitive(p: JSONObject, material: GlbMaterial): GlbPrimitive {
            val a = p.getJSONObject("attributes")
            fun get(name: String) = if (a.has(name)) accessor(a.getInt(name)) else null
            val pos = get("POSITION") ?: throw GlbException("Part of this model has no shape.")
            val n = pos.size / 3
            val indices = if (p.has("indices")) accessor(p.getInt("indices")).let { f -> IntArray(f.size) { f[it].toInt() } } else IntArray(n) { it }
            if (indices.any { it !in 0 until n }) throw GlbException("This GLB file is damaged or incomplete.")
            val normal = get("NORMAL") ?: normals(pos, indices)
            val uv = get("TEXCOORD_0"); val color = get("COLOR_0"); val joints = get("JOINTS_0"); val weights = get("WEIGHTS_0")
            val cs = if (color != null) color.size / n else 0
            val out = FloatArray(n * STRIDE)
            for (i in 0 until n) {
                val o = i * STRIDE
                for (k in 0..2) { out[o + k] = pos[i * 3 + k]; out[o + 3 + k] = normal[i * 3 + k] }
                if (uv != null) { out[o + 6] = uv[i * 2]; out[o + 7] = uv[i * 2 + 1] }
                for (k in 0..3) out[o + 8 + k] = if (color != null && k < cs) (if (k < 3) srgb(color[i * cs + k]) else color[i * cs + k]) else 1f
                if (joints != null && weights != null) {
                    var sum = 0f; for (k in 0..3) sum += weights[i * 4 + k]
                    for (k in 0..3) { out[o + 12 + k] = joints[i * 4 + k]; out[o + 16 + k] = if (sum > 0f) weights[i * 4 + k] / sum else if (k == 0) 1f else 0f }
                }
            }
            return GlbPrimitive(out, indices, material)
        }

        private fun normals(pos: FloatArray, index: IntArray): FloatArray {
            val out = FloatArray(pos.size)
            for (t in 0 until index.size / 3) {
                val (a, b, c) = IntArray(3) { index[t * 3 + it] * 3 }
                val u = FloatArray(3) { pos[b + it] - pos[a + it] }; val v = FloatArray(3) { pos[c + it] - pos[a + it] }
                val f = floatArrayOf(u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0])
                for (q in intArrayOf(a, b, c)) for (k in 0..2) out[q + k] += f[k]
            }
            return out
        }

        /** Reads any accessor as floats, undoing integer normalisation. */
        private fun accessor(index: Int): FloatArray {
            val a = list("accessors").getJSONObject(index)
            if (a.has("sparse")) throw GlbException("This model uses sparse data, which isn't supported. Export it again without shape keys.")
            val parts = when (a.getString("type")) { "SCALAR" -> 1; "VEC2" -> 2; "VEC3" -> 3; "VEC4", "MAT2" -> 4; "MAT3" -> 9; else -> 16 }
            val type = a.getInt("componentType"); val size = when (type) { 5120, 5121 -> 1; 5122, 5123 -> 2; else -> 4 }
            val count = a.getInt("count"); val norm = a.optBoolean("normalized")
            if (count < 0 || count.toLong() * parts > 20_000_000) throw GlbException("This model is too big for the phone.")
            val out = FloatArray(count * parts)
            if (!a.has("bufferView")) return out
            val v = list("bufferViews").getJSONObject(a.getInt("bufferView"))
            val stride = v.optInt("byteStride").takeIf { it > 0 } ?: (parts * size)
            val base = binStart + v.optInt("byteOffset") + a.optInt("byteOffset")
            if (count > 0 && base + (count - 1L) * stride + parts * size > binStart.toLong() + binSize) throw GlbException("This GLB file is damaged or incomplete.")
            for (i in 0 until count) for (k in 0 until parts) {
                val at = base + i * stride + k * size
                out[i * parts + k] = when (type) {
                    5120 -> file.get(at).toFloat().let { if (norm) maxOf(it / 127f, -1f) else it }
                    5121 -> (file.get(at).toInt() and 255).toFloat().let { if (norm) it / 255f else it }
                    5122 -> file.getShort(at).toFloat().let { if (norm) maxOf(it / 32767f, -1f) else it }
                    5123 -> (file.getShort(at).toInt() and 65535).toFloat().let { if (norm) it / 65535f else it }
                    5125 -> (file.getInt(at).toLong() and 0xFFFFFFFFL).toFloat()
                    else -> file.getFloat(at)
                }
            }
            return out
        }
    }
}

object Quat {
    fun fromColumns(m: FloatArray): FloatArray {
        val (m00, m10, m20) = m; val m01 = m[3]; val m11 = m[4]; val m21 = m[5]; val m02 = m[6]; val m12 = m[7]; val m22 = m[8]
        val t = m00 + m11 + m22
        val q = when {
            t > 0 -> { val s = sqrt(t + 1) * 2; floatArrayOf((m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s, s / 4) }
            m00 > m11 && m00 > m22 -> { val s = sqrt(1 + m00 - m11 - m22) * 2; floatArrayOf(s / 4, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s) }
            m11 > m22 -> { val s = sqrt(1 + m11 - m00 - m22) * 2; floatArrayOf((m01 + m10) / s, s / 4, (m12 + m21) / s, (m02 - m20) / s) }
            else -> { val s = sqrt(1 + m22 - m00 - m11) * 2; floatArrayOf((m02 + m20) / s, (m12 + m21) / s, s / 4, (m10 - m01) / s) }
        }
        return q
    }

    /** Shortest-way blend from [a] at [ao] to [b] at [bo], written to [out] at [oo]. */
    fun slerp(a: FloatArray, ao: Int, b: FloatArray, bo: Int, k: Float, out: FloatArray, oo: Int) {
        var dot = 0f; for (i in 0..3) dot += a[ao + i] * b[bo + i]
        val sign = if (dot < 0) -1f else 1f; dot = abs(dot)
        var wa = 1 - k; var wb = k
        if (dot < .9995f) { val th = acos(dot); val sn = sin(th); wa = sin((1 - k) * th) / sn; wb = sin(k * th) / sn }
        var l = 0f; for (i in 0..3) { out[oo + i] = a[ao + i] * wa + b[bo + i] * wb * sign; l += out[oo + i] * out[oo + i] }
        l = sqrt(l).coerceAtLeast(1e-9f); for (i in 0..3) out[oo + i] /= l
    }
}

/** The skeleton at one moment. Changing clip fades from whatever pose it was in. */
class GlbPose(private val glb: Glb) {
    val world = FloatArray(glb.nodes.size * 16)
    val used = BooleanArray(glb.nodes.size)
    private val local = FloatArray(glb.nodes.size * 10) // t3 r4 s3
    private val from = FloatArray(local.size)
    private var clip: GlbClip? = null
    private var time = 0f
    private var fade = 1f
    private var started = false
    private val order = ArrayList<Pair<Int, Int>>() // node, parent

    init {
        fun visit(n: Int, parent: Int) { if (used[n]) return; used[n] = true; order += n to parent; glb.nodes[n].kids.forEach { visit(it, n) } }
        glb.roots.forEach { visit(it, -1) }
    }

    /** Advances [next] by [dt]. [travelling] clips have their forward drift removed, because the joystick does the moving. */
    fun update(next: GlbClip?, dt: Float, travelling: Boolean = false, restart: Boolean = false) {
        if (next !== clip || restart) { clip = next; time = 0f; if (started) { local.copyInto(from); fade = 0f } }
        time += dt
        glb.nodes.forEachIndexed { i, n -> n.t.copyInto(local, i * 10); n.r.copyInto(local, i * 10 + 3); n.s.copyInto(local, i * 10 + 7) }
        clip?.let { c -> for (ch in c.channels) sample(ch, time % c.seconds, travelling, c.seconds) }
        if (fade < 1f) {
            fade = minOf(1f, fade + dt / .22f)
            for (i in glb.nodes.indices) {
                val o = i * 10
                for (k in intArrayOf(0, 1, 2, 7, 8, 9)) local[o + k] = from[o + k] + (local[o + k] - from[o + k]) * fade
                Quat.slerp(from, o + 3, local, o + 3, fade, local, o + 3)
            }
        }
        started = true
        for ((n, parent) in order) {
            val o = n * 10; val x = local[o + 3]; val y = local[o + 4]; val z = local[o + 5]; val w = local[o + 6]
            val sx = local[o + 7]; val sy = local[o + 8]; val sz = local[o + 9]
            val m = floatArrayOf(
                (1 - 2 * (y * y + z * z)) * sx, 2 * (x * y + z * w) * sx, 2 * (x * z - y * w) * sx, 0f,
                2 * (x * y - z * w) * sy, (1 - 2 * (x * x + z * z)) * sy, 2 * (y * z + x * w) * sy, 0f,
                2 * (x * z + y * w) * sz, 2 * (y * z - x * w) * sz, (1 - 2 * (x * x + y * y)) * sz, 0f, local[o], local[o + 1], local[o + 2], 1f,
            )
            if (parent < 0) m.copyInto(world, n * 16) else multiply(world, parent * 16, m, 0, world, n * 16)
        }
    }

    fun jointMatrices(skin: GlbSkin, out: FloatArray = FloatArray(skin.joints.size * 16)): FloatArray {
        skin.joints.forEachIndexed { i, j -> multiply(world, j * 16, skin.inverseBind[i], 0, out, i * 16) }
        return out
    }

    private fun sample(c: GlbChannel, t: Float, travelling: Boolean, length: Float) {
        val size = if (c.path == 'r') 4 else 3
        val o = c.node * 10 + when (c.path) { 't' -> 0; 'r' -> 3; else -> 7 }
        var hi = c.times.binarySearch(t).let { if (it < 0) -it - 1 else it }.coerceIn(0, c.times.size - 1)
        val lo = if (c.times[hi] <= t) hi else maxOf(0, hi - 1)
        hi = minOf(lo + 1, c.times.size - 1)
        val span = c.times[hi] - c.times[lo]; val k = if (span <= 0f || c.step) 0f else ((t - c.times[lo]) / span).coerceIn(0f, 1f)
        val v = c.values
        if (c.cubic) {
            val a = lo * size * 3; val b = hi * size * 3; val k2 = k * k; val k3 = k2 * k
            for (i in 0 until size) local[o + i] = (2 * k3 - 3 * k2 + 1) * v[a + size + i] + (k3 - 2 * k2 + k) * span * v[a + 2 * size + i] + (3 * k2 - 2 * k3) * v[b + size + i] + (k3 - k2) * span * v[b + i]
            if (size == 4) Quat.slerp(local, o, local, o, 0f, local, o)
        } else if (size == 4) Quat.slerp(v, lo * 4, v, hi * 4, k, local, o)
        else for (i in 0..2) local[o + i] = v[lo * 3 + i] + (v[hi * 3 + i] - v[lo * 3 + i]) * k
        if (travelling && c.path == 't' && !c.cubic) { val last = (c.times.size - 1) * 3; for (i in 0..2) local[o + i] -= (v[last + i] - v[i]) * (t / length) }
    }

    private fun multiply(a: FloatArray, ao: Int, b: FloatArray, bo: Int, out: FloatArray, oo: Int) {
        for (c in 0..3) for (r in 0..3) out[oo + c * 4 + r] = a[ao + r] * b[bo + c * 4] + a[ao + 4 + r] * b[bo + c * 4 + 1] + a[ao + 8 + r] * b[bo + c * 4 + 2] + a[ao + 12 + r] * b[bo + c * 4 + 3]
    }
}
