package com.wobblecam.app

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import com.wobblecam.app.gl.Anim
import com.wobblecam.app.gl.Glb
import com.wobblecam.app.gl.GlbClip
import com.wobblecam.app.gl.GlbException
import com.wobblecam.app.record.Memes
import com.wobblecam.app.record.Sounds
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/** A button under the camera. [clip] names an animation inside the GLB. */
data class Move(val label: String, val clip: String, val sound: String? = null)

/** A 3D character made of a folder: character.json, a GLB model and optional WAV sounds. See docs/CHARACTERS.md. */
class CharacterPackage(
    val id: String, val name: String, val color: Long, val categories: Set<Category>, val hot: Boolean,
    val model: String, val height: Float, val yaw: Float,
    val idle: String?, val walk: String?, val run: String?, val moves: List<Move>,
    /** Where an imported package lives, or null when it ships inside the app. */
    val folder: File?, private val open: (String) -> InputStream, val order: Int = 99,
) {
    /** The ready-made card picture, if the package has one. */
    fun picture(): ByteArray? = runCatching { open("thumb.webp").use { it.readBytes() } }.getOrNull()
    fun readModel() = open(model).use { it.readBytes() }
    fun clip(glb: Glb, name: String?): GlbClip? = if (name == null) null else glb.clips.find { it.name == name }

    fun sound(move: Move): ShortArray? {
        val s = move.sound ?: return null
        if (s.endsWith(".wav", true)) return runCatching { open(s).use { Sounds.wav(it.readBytes()) } }.getOrNull()
        return Anim.entries.find { it.name.equals(s, true) }?.let(Sounds::forMove) ?: Memes.find(s)?.pcm
    }

    fun toFilter() = Filter(id, name, categories, color, Effect.Character(id, moves, this), hot)

    companion object {
        fun read(json: JSONObject, folder: File?, open: (String) -> InputStream): CharacterPackage {
            fun text(k: String) = json.optString(k).ifBlank { null }
            val moves = json.optJSONArray("moves") ?: JSONArray()
            val names = json.optJSONArray("categories") ?: JSONArray()
            val categories = (0 until names.length()).mapNotNull { i -> Category.entries.find { it.name.equals(names.getString(i), true) } }.toSet()
            return CharacterPackage(
                json.getString("id"), json.getString("name"), 0xFF000000 or json.optString("color", "#B58CFF").removePrefix("#").toLong(16),
                if (folder != null) categories + Category.MINE else categories.ifEmpty { setOf(Category.PALS) }, json.optBoolean("hot"),
                json.optString("model", "model.glb"), json.optDouble("height", 1.0).toFloat().coerceIn(.2f, 2f), json.optDouble("yaw", 0.0).toFloat(),
                text("idle"), text("walk"), text("run"),
                (0 until moves.length()).map { i -> moves.getJSONObject(i).let { Move(it.getString("label"), it.getString("clip"), sound = it.optString("sound").ifBlank { null }) } },
                folder, open, json.optInt("order", 99),
            )
        }

        /** Works out idle, walk, run and moves from the animation names, for a GLB that came without a character.json. */
        fun describe(id: String, name: String, model: String, clips: List<String>): JSONObject {
            fun find(vararg words: String) = words.firstNotNullOfOrNull { w -> clips.firstOrNull { it.contains(w, true) } }
            val walk = find("walk"); val run = find("run", "jog"); val idle = find("idle", "stand", "breath")
            val moves = JSONArray()
            clips.filter { it != idle && it != walk && it != run }.take(12).forEach { c ->
                val label = c.substringAfterLast('|').replace('_', ' ').trim().ifBlank { c }.take(16).replaceFirstChar { it.uppercase() }
                val sound = Anim.entries.firstOrNull { it != Anim.IDLE && c.contains(it.name, true) }?.name?.lowercase()
                moves.put(JSONObject().put("label", label).put("clip", c).apply { if (sound != null) put("sound", sound) })
            }
            return JSONObject().put("id", id).put("name", name).put("model", model).put("moves", moves).put("categories", JSONArray().put("PALS"))
                .apply { if (idle != null) put("idle", idle); if (walk != null) put("walk", walk); if (run != null) put("run", run) }
        }
    }
}

/** Every filter the app can show: built in, shipped as a package, and added by the person using it. */
object Catalog {
    private const val MAX_BYTES = 60L * 1024 * 1024
    val added = mutableStateListOf<Filter>()
    private var loaded = false
    /** Characters in the order set by tools/cast2.py, then the face effects. */
    private var builtIn = FILTERS
    val all get() = builtIn + added

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val assets = context.assets
        val shipped = assets.list("characters").orEmpty().mapNotNull { dir ->
            runCatching { CharacterPackage.read(JSONObject(assets.open("characters/$dir/character.json").bufferedReader().use { it.readText() }), null) { assets.open("characters/$dir/$it") } }.getOrNull()
        }.sortedBy { it.order }.map { it.toFilter() }
        builtIn = shipped + FILTERS
        root(context).listFiles()?.sortedByDescending { it.lastModified() }?.forEach { d -> runCatching { readFolder(d) }.onSuccess { added += it } }
    }

    private fun root(context: Context) = File(context.filesDir, "characters").apply { mkdirs() }
    private fun readFolder(dir: File) = CharacterPackage.read(JSONObject(File(dir, "character.json").readText()), dir) { File(dir, it).inputStream() }.toFilter()

    fun remove(filter: Filter) {
        val folder = (filter.effect as? Effect.Character)?.pack?.folder ?: return
        added.remove(filter); folder.deleteRecursively()
    }

    /** Adds a .glb, or a .zip holding one, to "Mine". Run off the main thread. Throws [GlbException] with a message to show. */
    fun import(context: Context, uri: Uri, fileName: String): Filter {
        val id = "mine_${System.currentTimeMillis()}"
        val dir = File(root(context), ".$id").apply { mkdirs() }
        try {
            val stream = context.contentResolver.openInputStream(uri) ?: throw GlbException("That file couldn't be opened.")
            stream.buffered().use { input ->
                input.mark(8); val head = ByteArray(4); input.read(head); input.reset()
                if (String(head, Charsets.ISO_8859_1).startsWith("PK")) unzip(input, dir) else copy(input, File(dir, "model.glb"), MAX_BYTES)
            }
            val info = File(dir, "character.json")
            val given = if (info.exists()) runCatching { JSONObject(info.readText()) }.getOrNull() else null
            val model = given?.optString("model")?.ifBlank { null } ?: dir.listFiles()?.firstOrNull { it.extension.equals("glb", true) }?.name ?: throw GlbException("There is no GLB model in that file.")
            if (File(model).name != model || !File(dir, model).exists()) throw GlbException("There is no GLB model in that file.")
            val glb = Glb.parse(File(dir, model).readBytes())
            val name = given?.optString("name")?.ifBlank { null } ?: fileName.substringBeforeLast('.').replace('_', ' ').trim().take(20).ifBlank { "My character" }
            val json = given?.takeIf { it.has("moves") } ?: CharacterPackage.describe(id, name, model, glb.clips.map { it.name })
            info.writeText(json.put("id", id).put("name", name).put("model", model).toString())
            val kept = File(root(context), id)
            if (!dir.renameTo(kept)) throw GlbException("There isn't enough free storage.")
            return readFolder(kept)
        } catch (e: GlbException) { throw e } catch (e: Exception) { throw GlbException("That file couldn't be read.") } finally { if (dir.exists()) dir.deleteRecursively() }
    }

    private fun copy(input: InputStream, to: File, limit: Long): Long {
        var total = 0L
        to.outputStream().use { out ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = input.read(buf); if (n < 0) break; total += n; if (total > limit) throw GlbException("That file is over 60 MB, which is too big."); out.write(buf, 0, n) }
        }
        return total
    }

    internal fun unzip(input: InputStream, dir: File) {
        var left = MAX_BYTES; var files = 0
        ZipInputStream(input).let { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name.replace('\\', '/').substringAfterLast('/') // folders are flattened, so nothing can land outside
                if (e.isDirectory || name.startsWith(".") || name.substringAfterLast('.').lowercase() !in setOf("glb", "json", "wav")) continue
                if (++files > 40) throw GlbException("That ZIP has too many files in it.")
                left -= copy(zip, File(dir, name), left)
            }
        }
    }
}
