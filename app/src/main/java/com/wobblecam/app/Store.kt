package com.wobblecam.app

import android.app.ActivityManager
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import com.wobblecam.app.gl.GlEngine
import com.wobblecam.app.record.Recorder
import java.io.File
import kotlin.concurrent.thread

val File.isPhoto get() = extension == "jpg"

/** Saved videos and photos. The app keeps its own copy for the Collection and puts another in the phone's gallery. */
class Store(private val context: Context) {
    private val dir = File(context.filesDir, "videos").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("wobble", Context.MODE_PRIVATE)

    var introDone: Boolean
        get() = prefs.getBoolean("intro", false)
        set(v) = prefs.edit().putBoolean("intro", v).apply()

    /** 1080p instead of 720p. On unless the phone is too simple for it. */
    var sharp: Boolean
        get() = prefs.getBoolean("sharp", sharpPossible)
        set(v) = prefs.edit().putBoolean("sharp", v).apply()
    val sharpPossible by lazy { Recorder.sharpPossible && !context.getSystemService(ActivityManager::class.java).isLowRamDevice }

    fun tempFile() = File(context.cacheDir, "take.mp4").also { it.delete() }
    fun videos(): List<File> = dir.listFiles { f -> f.extension == "mp4" || f.isPhoto }?.sortedByDescending { it.lastModified() }.orEmpty()

    /** Returns the stored file and whether the gallery copy worked. */
    fun save(take: File): Pair<File, Boolean> {
        val kept = File(dir, "WobbleCam_${System.currentTimeMillis()}.mp4")
        if (!take.renameTo(kept)) { take.copyTo(kept); take.delete() }
        return kept to runCatching { exportToGallery(kept) }.isSuccess
    }

    fun savePhoto(photo: Bitmap): Pair<File, Boolean> {
        val kept = File(dir, "WobbleCam_${System.currentTimeMillis()}.jpg")
        kept.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        return kept to runCatching { exportToGallery(kept) }.isSuccess
    }

    private fun exportToGallery(file: File) {
        val resolver = context.contentResolver
        val photo = file.isPhoto
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, if (photo) "image/jpeg" else "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (photo) "Pictures/WobbleCam" else "Movies/WobbleCam")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        val table = if (photo) MediaStore.Images.Media.getContentUri(volume) else MediaStore.Video.Media.getContentUri(volume)
        val uri = resolver.insert(table, values) ?: error("No gallery entry")
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    fun share(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType(if (file.isPhoto) "image/jpeg" else "video/mp4").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, if (file.isPhoto) "Share photo" else "Share video").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun poster(file: File, full: Boolean = false): Bitmap? {
        if (file.isPhoto) return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = if (full) 1 else 2 })
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.path)
            r.getScaledFrameAtTime(300_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 360, 640)
        } catch (_: Exception) { null } finally { r.release() }
    }
}

/** Pictures of the 3D characters, drawn by the app itself once and then kept until the next update. */
object Thumbs {
    val images = mutableStateMapOf<String, ImageBitmap>()
    private var folder: File? = null

    fun load(context: Context) {
        if (folder != null) return
        val version = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val root = File(context.cacheDir, "thumbs")
        val dir = File(root, "$version").also { folder = it }
        thread(name = "thumbs") {
            root.listFiles()?.filter { it != dir }?.forEach { it.deleteRecursively() }
            dir.mkdirs()
            val missing = Catalog.all.filter { f ->
                if (f.effect !is Effect.Character) return@filter false
                val id = f.effect.id
                val kept = f.effect.pack.picture()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: File(dir, "$id.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
                if (kept != null) images[id] = kept.asImageBitmap()
                kept == null
            }
            if (missing.isEmpty()) return@thread
            val engine = GlEngine()
            for (f in missing) draw(engine, f)
            engine.release()
        }
    }

    /** Draws the picture of a newly added character. Blocks; call off the main thread. */
    fun add(filter: Filter) { val engine = GlEngine(); draw(engine, filter); engine.release() }

    private fun draw(engine: GlEngine, filter: Filter) {
        val pal = filter.effect as? Effect.Character ?: return
        val picture = engine.thumbnail(pal, 400) ?: return
        images[pal.id] = picture.asImageBitmap()
        runCatching {
            val part = File(folder, "${pal.id}.part")
            part.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            part.renameTo(File(folder, "${pal.id}.png"))
        }
    }
}
