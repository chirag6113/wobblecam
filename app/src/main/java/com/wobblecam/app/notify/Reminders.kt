package com.wobblecam.app.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wobblecam.app.Catalog
import com.wobblecam.app.Effect
import com.wobblecam.app.MainActivity
import com.wobblecam.app.R
import com.wobblecam.app.gl.GlEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.random.Random

/** One message a day from one of the characters, made on the phone. Only after the person has said yes. */
class Reminders(private val context: Context) {
    private val prefs = context.getSharedPreferences("notes", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** True once the person has answered the question, whatever the answer was. */
    var asked: Boolean
        get() = prefs.getBoolean("asked", false)
        set(v) = prefs.edit().putBoolean("asked", v).apply()

    /** The phone's own question was answered with no before. */
    var refused: Boolean
        get() = prefs.getBoolean("refused", false)
        set(v) = prefs.edit().putBoolean("refused", v).apply()

    val allowed get() = (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    val on get() = prefs.getBoolean("on", false) && allowed

    fun turn(on: Boolean) {
        prefs.edit().putBoolean("on", on).putBoolean("asked", true).apply()
        if (on) { channel(); schedule(ExistingWorkPolicy.REPLACE) } else { WorkManager.getInstance(context).cancelUniqueWork(WORK); manager.cancelAll() }
    }

    /** Call when the app opens: remembers the time, and puts the next message back in the queue if it got lost. */
    fun opened() {
        prefs.edit().putLong("opened", System.currentTimeMillis()).apply()
        if (on) schedule(ExistingWorkPolicy.KEEP)
    }

    fun schedule(policy: ExistingWorkPolicy) {
        val now = LocalDateTime.now()
        val wait = Duration.between(now, nextTime(now))
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, policy, OneTimeWorkRequestBuilder<NoteWorker>().setInitialDelay(wait).build())
    }

    /** Not while someone is already using the app, and never late in the evening if the phone was asleep at the planned time. */
    fun goodMoment(now: LocalTime = LocalTime.now()) = now.hour in 9..21 && System.currentTimeMillis() - prefs.getLong("opened", 0) > 2 * 3600_000L

    /** Draws and shows the next message. Slow; call off the main thread. Returns who wrote it. */
    fun show(): String? {
        if (!allowed) return null
        Catalog.load(context)
        val here = Catalog.all.associateBy { it.id }; val today = LocalDate.now()
        val everyone = NOTES.filter { n -> here[n.id]?.let { Deck.allowed(it.categories, today) } == true }.map { it.id }
        val (id, left) = Deck.deal(everyone, prefs.getString("left", "").orEmpty().split(",").filter { it.isNotEmpty() }, prefs.getString("last", null)) ?: return null
        val note = NOTES.first { it.id == id }
        channel()
        manager.notify(id, 1, build(note))
        prefs.edit().putString("left", left.joinToString(",")).putString("last", id).apply()
        return id
    }

    /** The character, freshly drawn in 3D in the pose of this note, or its card picture if that fails. */
    fun picture(note: Note): Bitmap? {
        val filter = Catalog.all.find { it.id == note.id } ?: return null
        val pal = filter.effect as? Effect.Character ?: return null
        val engine = GlEngine()
        val drawn = try { runCatching { engine.thumbnail(pal, 1080, note.move, note.at, back = 2f) }.getOrNull() } finally { engine.release() }
        val body = drawn ?: pal.pack.picture()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: return null
        return NoteArt.card(body, filter.color.toInt(), note.shout, NOTES.indexOf(note))
    }

    private fun build(note: Note): Notification {
        val filter = Catalog.all.first { it.id == note.id }
        val open = Intent(context, MainActivity::class.java).setAction("note.${note.id}").putExtra(OPEN, note.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, note.id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val face = (filter.effect as? Effect.Character)?.pack?.picture()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { NoteArt.badge(it, filter.color.toInt()) }
        return Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notify).setColor(0xFF6A47FF.toInt())
            .setContentTitle(note.title).setContentText(note.text).setContentIntent(tap).setAutoCancel(true)
            // Gone before the next one comes, so they never pile up.
            .setTimeoutAfter(20 * 3600_000L)
            .addAction(Notification.Action.Builder(null as Icon?, "Film with ${filter.name}", tap).build())
            .apply {
                if (face != null) setLargeIcon(face)
                val wide = picture(note)
                style = if (wide == null) Notification.BigTextStyle().bigText(note.text) else Notification.BigPictureStyle().bigPicture(wide).setSummaryText(note.text)
                    .apply { if (Build.VERSION.SDK_INT >= 31) { setContentDescription("${filter.name} saying: ${note.shout}"); showBigPictureWhenCollapsed(true) } }
            }.build()
    }

    private fun channel() = manager.createNotificationChannel(
        NotificationChannel(CHANNEL, "Character messages", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "One fun idea a day from one of the characters" },
    )

    companion object {
        const val OPEN = "open_filter"
        private const val CHANNEL = "characters"
        private const val WORK = "daily-note"

        /** Some time between 5 and 8 in the evening, today if that is still ahead, otherwise tomorrow. */
        fun nextTime(now: LocalDateTime): LocalDateTime {
            fun on(day: LocalDate) = day.atTime(17, 0).plusMinutes(Random(day.toEpochDay()).nextLong(180))
            return on(now.toLocalDate()).takeIf { it.isAfter(now.plusMinutes(1)) } ?: on(now.toLocalDate().plusDays(1))
        }
    }
}

class NoteWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Default) {
        val notes = Reminders(applicationContext)
        if (notes.on) {
            runCatching { if (notes.goodMoment()) notes.show() }
            notes.schedule(ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
        Result.success()
    }
}
