package com.wobblecam.app.record

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.wobblecam.app.gl.Anim
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** A loop synthesised on the phone, so there is nothing to download and nothing to license. [make] replaces the built-in band. */
data class Track(val id: String, val name: String, val mood: String, val bpm: Int, val chords: List<Int>, val melody: List<Int?>, val swing: Float = 0f, val make: (() -> ShortArray)? = null)

// Chords are root notes (MIDI); melodies are semitones above the root, one per half beat, null = rest.
val TRACKS = listOf(
    Track("bounce", "Bouncy Paws", "Happy", 122, listOf(48, 45, 53, 55), listOf(12, null, 16, 19, null, 16, 12, 14, 16, null, 19, 24, null, 19, 16, null)),
    Track("sneak", "Sneaky Steps", "Silly", 96, listOf(45, 45, 50, 52), listOf(12, 15, null, 12, 18, null, 17, null, 12, 15, null, 19, 18, 17, 15, null), swing = .16f),
    Track("turbo", "Turbo Toast", "Hype", 138, listOf(43, 46, 48, 50), listOf(12, 12, 24, 12, 22, 12, 19, 17, 12, 12, 24, 12, 26, 24, 22, 19)),
    Track("moon", "Moon Jelly", "Chill", 84, listOf(50, 47, 43, 45), listOf(19, null, null, 16, null, 14, 12, null, 16, null, null, 12, null, null, 11, null), swing = .1f),
)

object Music {
    private val cache = HashMap<String, ShortArray>()

    @Synchronized fun pcm(track: Track): ShortArray = track.make?.let { if (track.id == "phone") it() else cache.getOrPut(track.id, it) } ?: cache.getOrPut(track.id) { render(track) }

    internal fun render(t: Track): ShortArray {
        val rate = Recorder.RATE
        val half = (rate * 30f / t.bpm).toInt() // samples in half a beat
        val steps = t.chords.size * 16 // two 4/4 bars per chord
        val out = FloatArray(half * steps)
        val rnd = Random(t.id.hashCode())
        fun hz(note: Int) = 440f * 2f.pow((note - 69) / 12f)
        fun add(step: Int, seconds: Float, f: (Float) -> Float) {
            val start = step * half + if (step % 2 == 1) (half * t.swing).toInt() else 0
            for (i in 0 until (seconds * rate).toInt()) out[(start + i) % out.size] += f(i / rate.toFloat()) // tails wrap, so the loop is seamless
        }
        fun sine(f: Float, s: Float) = sin(2 * PI.toFloat() * f * s)
        fun square(f: Float, s: Float) = sine(f, s) + sine(f * 3, s) / 3f + sine(f * 5, s) / 5f
        for (step in 0 until steps) {
            val root = t.chords[step / 16]
            if (step % 2 == 0) add(step, .22f) { s -> sin(2 * PI.toFloat() * (48 * s + 9f * (1 - exp(-s * 30)))) * exp(-s * 16) * .85f }
            if (step % 4 == 2) add(step, .16f) { s -> (rnd.nextFloat() * 2 - 1) * exp(-s * 24) * .32f }
            if (step % 2 == 1) add(step, .05f) { s -> (rnd.nextFloat() * 2 - 1) * exp(-s * 90) * .2f }
            val bass = hz(root - 12 + if (step % 8 == 6) 7 else 0)
            if (step % 2 == 1 || step % 8 == 0) add(step, .26f) { s -> square(bass, s) * exp(-s * 7) * .26f }
            t.melody[step % t.melody.size]?.let { n -> val f = hz(root + n + 12); add(step, .34f) { s -> (square(f, s) * .5f + sine(f * 2, s) * .3f) * exp(-s * 8) * minOf(1f, s * 300) * .2f } }
            if (step % 8 == 0) for (n in intArrayOf(12, 16, 19)) { val f = hz(root + n); add(step, 1.4f) { s -> sine(f, s) * exp(-s * 2.2f) * minOf(1f, s * 60) * .07f } }
        }
        val peak = out.maxOf { kotlin.math.abs(it) }.coerceAtLeast(.01f)
        return ShortArray(out.size) { (out[it] / peak * 27000).toInt().toShort() }
    }
}

/** Short synthesised sounds that go with the character moves. */
object Sounds {
    private val cache = HashMap<Anim, ShortArray>()

    @Synchronized fun forMove(anim: Anim): ShortArray? = if (anim == Anim.IDLE) null else cache.getOrPut(anim) { render(anim) }

    /** Reads a 16-bit PCM WAV of any rate, up to ten seconds, as mono at the recorder's rate. */
    fun wav(bytes: ByteArray): ShortArray? {
        val b = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        if (bytes.size < 44 || String(bytes, 0, 4) != "RIFF") return null
        var at = 12; var channels = 0; var rate = 0
        while (at + 8 <= bytes.size) {
            val id = String(bytes, at, 4); val size = b.getInt(at + 4)
            if (size < 0) return null
            if (id == "fmt ") { if (b.getShort(at + 8).toInt() != 1 || b.getShort(at + 22).toInt() != 16) return null; channels = b.getShort(at + 10).toInt(); rate = b.getInt(at + 12) }
            if (id == "data") {
                if (channels !in 1..2 || rate < 4000) return null
                val frames = minOf(size, bytes.size - at - 8) / (2 * channels); val start = at + 8
                return ShortArray(minOf(frames.toLong() * Recorder.RATE / rate, Recorder.RATE * 10L).toInt()) { i ->
                    val f = (i.toLong() * rate / Recorder.RATE).toInt(); var sum = 0
                    for (c in 0 until channels) sum += b.getShort(start + (f * channels + c) * 2)
                    (sum / channels).toShort()
                }
            }
            at += 8 + size + (size and 1)
        }
        return null
    }

    private fun render(anim: Anim): ShortArray {
        val rnd = Random(7)
        // Pitch over time plus a noise share; phase is accumulated so slides stay smooth.
        fun tone(seconds: Float, noise: Float = 0f, pitch: (Float) -> Float, level: (Float) -> Float): ShortArray {
            var phase = 0f; var low = 0f
            return ShortArray((seconds * Recorder.RATE).toInt()) {
                val s = it / Recorder.RATE.toFloat(); val k = s / seconds
                phase = (phase + pitch(k) / Recorder.RATE) % 1f
                low += ((rnd.nextFloat() * 2 - 1) - low) * .25f
                val v = sin(2 * PI.toFloat() * phase) * (1 - noise) + low * noise * 2f
                (v * level(k) * minOf(1f, s * 200) * minOf(1f, (seconds - s) * 60) * 20000).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return when (anim) {
            Anim.WAVE -> tone(.42f, pitch = { if (it < .45f) 620f else 880f }, level = { if (it in .4f.. .5f) 0f else .7f })
            Anim.JUMP -> tone(.5f, pitch = { 180f + 520f * it + 40f * sin(it * 60f) }, level = { 1f - it * .8f })
            Anim.SPIN -> tone(.8f, noise = .85f, pitch = { 300f + 500f * it }, level = { sin(it * PI.toFloat()) })
            Anim.FLIP -> tone(.75f, pitch = { if (it < .5f) 400f + 1400f * it else 1800f - 1400f * it }, level = { .7f })
            Anim.FLY -> tone(1.6f, noise = .35f, pitch = { 70f + 130f * it }, level = { sin(it * PI.toFloat()) })
            else -> tone(.34f, noise = .5f, pitch = { 520f }, level = { exp(-it * 5f) })
        }
    }
}

/** Plays one loop, or one sound, through the speaker. */
class MusicPlayer {
    private var track: AudioTrack? = null

    fun play(pcm: ShortArray, loop: Boolean = true) {
        stop()
        track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(Recorder.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build().apply {
                write(pcm, 0, pcm.size); if (loop) setLoopPoints(0, pcm.size, -1); play()
            }
    }

    fun stop() { track?.run { runCatching { stop() }; release() }; track = null }
}
