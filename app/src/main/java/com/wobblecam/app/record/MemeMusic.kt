package com.wobblecam.app.record

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Loops for the "Meme" part of the music list: our own beats, and our own arrangements of tunes whose composers
 * died over a century ago (or that are traditional), so nobody needs to be paid or asked.
 *
 * Notes are written "C5:1.5", a note and its length in beats (half a beat if left out), with r for a rest.
 */
private enum class Voice { BELL, PLUCK, ORGAN, BRASS, REED }
private enum class Beat(val length: Float) { PHONK(4f), TRAP(4f), DHOL(4f), OOMPAH(2f), MARCH(4f), NONE(4f) }

private fun parse(tune: String): List<Triple<Float, Float, Int?>> {
    var at = 0f
    return tune.trim().split(Regex("\\s+")).map { word ->
        val (name, long) = (word + ":.5").split(":").let { it[0] to it[1].toFloat() }
        val note = if (name == "r") null else "C D EF G A B".indexOf(name[0]) + (if (name[1] == '#') 1 else if (name[1] == 'b') -1 else 0) + 12 * (name.last().digitToInt() + 1)
        Triple(at, long, note).also { at += long }
    }
}

private fun meme(id: String, name: String, mood: String, bpm: Int, beat: Beat, voice: Voice, tune: String, bass: String, swing: Float = 0f) =
    Track(id, name, mood, bpm, emptyList(), emptyList(), make = { Synth(parse(tune).sumOf { it.second.toDouble() }.toFloat() * 60f / bpm, loop = true).apply { arrange(bpm, beat, voice, parse(tune), parse(bass), swing) }.finish() })

private fun hz(n: Int) = 440f * 2f.pow((n - 69) / 12f)
private fun fall(k: Float): (Float) -> Float = { exp(-it * k) }

private fun Synth.arrange(bpm: Int, beat: Beat, voice: Voice, tune: List<Triple<Float, Float, Int?>>, bass: List<Triple<Float, Float, Int?>>, swing: Float) {
    val b = 60f / bpm; val total = tune.last().let { it.first + it.second }
    fun kick(at: Float, v: Float = 1f) = note(at * b, .3f, { 48f + 110f * exp(-it * 35) }, { v * .95f * exp(-it * 10) })
    fun clap(at: Float, v: Float = 1f) { hiss(at * b, .2f, { .55f }, { v * .9f * exp(-it * 20) }, true); hiss(at * b + .014f, .12f, { .6f }, { v * .5f * exp(-it * 30) }, true) }
    fun hat(at: Float, v: Float = 1f) = hiss((at + if (at % 1f == .5f) swing else 0f) * b, .06f, { .95f }, { v * .35f * exp(-it * 70) }, true)
    fun drum(at: Float, low: Boolean, v: Float = 1f) = if (low) note(at * b, .34f, { 78f + 45f * exp(-it * 22) }, { v * exp(-it * 8) }) else { note(at * b, .12f, { 330f + 60f * exp(-it * 50) }, { v * .55f * exp(-it * 26) }); hiss(at * b, .05f, { .7f }, { v * .5f * exp(-it * 60) }, true) }

    var bar = 0f
    while (bar < total - .01f) {
        when (beat) {
            Beat.PHONK -> { for (x in floatArrayOf(0f, .75f, 1.5f, 2.5f)) kick(bar + x); clap(bar + 1); clap(bar + 3); for (i in 0..7) hat(bar + i * .5f, if (i % 2 == 1) 1.2f else .6f) }
            Beat.TRAP -> { for (x in floatArrayOf(0f, 1.5f, 2.5f)) kick(bar + x); clap(bar + 1); clap(bar + 3); for (i in 0..15) hat(bar + i * .25f, if (i % 4 == 0) 1f else .5f) }
            // The bhangra "chaal": a swung eight with the big side of the drum on 1, 6 and 7.
            Beat.DHOL -> { for (i in 0..7) drum(bar + i * .5f + if (i % 2 == 1) swing else 0f, false, if (i in setOf(0, 5, 6)) .6f else 1f); for (i in intArrayOf(0, 5, 6)) drum(bar + i * .5f + if (i % 2 == 1) swing else 0f, true, 1.1f); for (i in 0..3) hat(bar + i, .8f) }
            Beat.OOMPAH -> { for (i in 0..1) { kick(bar + i, .7f); clap(bar + i + .5f, .4f) } }
            Beat.MARCH -> { kick(bar, .9f); kick(bar + 2, .9f) }
            Beat.NONE -> Unit
        }
        bar += beat.length
    }
    val heavy = beat == Beat.PHONK || beat == Beat.TRAP
    for ((at, long, n) in bass) if (n != null) {
        if (heavy) note(at * b, long * b * .95f, { s -> hz(n) * (1 + .5f * exp(-s * 45)) }, { .62f * exp(-it * 1.6f) }) { kotlin.math.tanh(sine(it) * 3.2f) }
        else note(at * b, long * b * .85f, { hz(n) }, { .4f * exp(-it * 3.5f) }) { sine(it) + .35f * sine(it * 2) + .15f * sine(it * 3) }
    }
    for ((at, long, n) in tune) if (n != null) {
        val f = hz(n); val t = (at + if (at % 1f == .5f) swing else 0f) * b; val hold = long * b
        when (voice) {
            Voice.BELL -> for ((k, v) in listOf(1f to .34f, 1.483f to .22f)) note(t, .32f, { f * k }, { v * (exp(-it * 16) + .35f * exp(-it * 7)) }) { if (it % 1f < .5f) 1f else -1f }
            Voice.PLUCK -> note(t, maxOf(hold, .5f), { f }, fall(4.5f)) { .42f * (sine(it) + .4f * sine(it * 2) + .2f * sine(it * 3) + .1f * sine(it * 5)) }
            Voice.ORGAN -> for (k in intArrayOf(1, 2, 3, 4, 6)) note(t, hold * .97f, { f * k }, { .26f / k })
            Voice.BRASS -> note(t, hold * .9f, { s -> f * (1 + .005f * sin(s * 34)) }, { s -> .3f * minOf(1f, s * 35) * (.75f + .25f * exp(-s * 6)) }) { p -> (1..7).sumOf { (sine(p * it) / it).toDouble() }.toFloat() }
            Voice.REED -> note(t, hold * .95f, { s -> f * (1 + .012f * sin(s * 38) * minOf(1f, s * 5) - .05f * exp(-s * 40)) }, { s -> .24f * minOf(1f, s * 40) }) { p -> sine(p) + .7f * sine(p * 2) + .8f * sine(p * 3) + .35f * sine(p * 4) + .3f * sine(p * 5) }
        }
    }
    if (heavy) drive(1.15f)
}

val MEME_TRACKS = listOf(
    meme("aura", "Aura Phonk", "Phonk", 132, Beat.PHONK, Voice.BELL,
        "E5 r E5 G5 r E5 D5 B4 E5 r E5 A5 r G5 E5 D5 C5 r C5 E5 r C5 B4 G4 A4 r A4 B4 r D5 B4 A4 E5 r E5 G5 r E5 D5 B4 E5 r E5 B5 r A5 G5 E5 C5 r E5 G5 r E5 D5 C5 B4 r B4 D#5 r F#5 D#5 B4",
        "E2:1.5 E2:1 E2:1.5 E2:1.5 E2:1 G2:1.5 C2:1.5 C2:1 C2:1.5 A1:1.5 A1:1 B1:1.5 E2:1.5 E2:1 E2:1.5 E2:1.5 E2:1 G2:1.5 C2:1.5 C2:1 C2:1.5 B1:1.5 B1:1 B1:1.5"),
    meme("drift", "Midnight Drift", "Phonk", 150, Beat.PHONK, Voice.BELL,
        "A4 A4 r C5 r A4 G4 r A4 A4 r D5 r C5 A4 r F4 F4 r A4 r F4 E4 r G4 G4 r B4 r D5 B4 G4",
        "A1:1.5 A1:1 A1:1.5 A1:1.5 A1:1 C2:1.5 F1:1.5 F1:1 F1:1.5 G1:1.5 G1:1 G1:1.5"),
    meme("dhol", "Dhol Dhamaal", "Desi", 104, Beat.DHOL, Voice.REED,
        "D5 E5 F5 E5 D5 C5 D5:1 D5 F5 G5 F5 E5 D5 E5:1 F5 G5 A5 G5 F5 E5 D5 C5 D5 C5 A4 C5 D5:1 r:1",
        "D3:1 A2 D3 D3:1 A2:1 D3:1 A2 D3 C3:1 C3:1 F2:1 C3 F2 C3:1 C3:1 D3:1 A2 D3 D3:1 A2:1", swing = .12f),
    meme("king", "Mountain King", "Sneaky", 138, Beat.OOMPAH, Voice.PLUCK,
        "A3 B3 C4 D4 E4 C4 E4:1 D#4 B3 D#4:1 D4 Bb3 D4:1 A3 B3 C4 D4 E4 C4 E4 A4 G4 E4 C4 E4 G4:2 " +
            "A4 B4 C5 D5 E5 C5 E5:1 D#5 B4 D#5:1 D5 Bb4 D5:1 A4 B4 C5 D5 E5 C5 E5 A5 G5 E5 C5 E5 G5:2",
        "A2:1 E2:1 A2:1 E2:1 B2:1 F#2:1 Bb2:1 F2:1 A2:1 E2:1 A2:1 E2:1 C3:1 G2:1 C3:1 G2:1 A2:1 E2:1 A2:1 E2:1 B2:1 F#2:1 Bb2:1 F2:1 A2:1 E2:1 A2:1 E2:1 C3:1 G2:1 C3:1 G2:1"),
    meme("cancan", "Can-Can Chaos", "Chase", 168, Beat.OOMPAH, Voice.BRASS,
        "C5:2 D5 F5 E5 D5 G5:1 G5:1 G5 A5 E5 F5 D5:1 D5:1 D5 F5 E5 D5 C5 C6 B5 A5 G5 F5 E5 D5",
        "C3:1 G2:1 B2:1 G2:1 C3:1 G2:1 C3:1 G2:1 B2:1 G2:1 B2:1 G2:1 C3:1 C3:1 G2:1 G2:1"),
    meme("funeral", "You Lost", "Funeral", 62, Beat.MARCH, Voice.BRASS,
        "Bb3:1 Bb3:.75 Bb3:.25 Bb3:2 Db4:.75 C4:.25 C4:.75 Bb3:.25 Bb3:.75 A3:.25 Bb3:1",
        "Bb2:1 F2:1 Bb2:1 F2:1 Bb2:1 F2:1 F2:1 Bb2:1"),
    meme("fate", "Dramatic Beethoven", "Trap", 140, Beat.TRAP, Voice.BRASS,
        "r G4 G4 G4 Eb4:2 r F4 F4 F4 D4:2 r G4 G4 G4 Eb4 Ab4 Ab4 Ab4 G4 Eb5 Eb5 Eb5 C5:2",
        "C2:1.5 C2:1 C2:1.5 G1:1.5 G1:1 G1:1.5 C2:1.5 C2:1 C2:1.5 F1:1.5 G1:1 C2:1.5"),
    meme("elise", "Elise Trap", "Trap", 75, Beat.TRAP, Voice.PLUCK,
        "E5:.25 D#5:.25 E5:.25 B4:.25 D5:.25 C5:.25 A4:.5 r:.25 C4:.25 E4:.25 A4:.25 B4:.5 r:.25 E4:.25 G#4:.25 B4:.25 C5:.5 r:.25 E4:.25 E5:.25 D#5:.25 " +
            "E5:.25 D#5:.25 E5:.25 B4:.25 D5:.25 C5:.25 A4:.5 r:.25 C4:.25 E4:.25 A4:.25 B4:.5 r:.25 E4:.25 C5:.25 B4:.25 A4:.5 r:.5 E5:.25 D#5:.25",
        "r:1.5 A1:1.5 E1:1.5 A1:1.5 r:1.5 A1:1.5 E1:1.5 A1:1.5"),
    meme("villain", "Villain Organ", "Evil", 66, Beat.NONE, Voice.ORGAN,
        "A4:.25 G4:.25 A4:2 G4:.25 F4:.25 E4:.25 D4:.25 C#4:.5 D4:2 r:2 A3:.25 G3:.25 A3:1.5 E3:.5 F3:.5 C#3:.5 D3:2.5 r:2",
        "r:4 D2:3 r:1 r:3.5 D2:3 r:1.5"),
    meme("jack", "Jack in the Box", "Creepy", 126, Beat.NONE, Voice.PLUCK,
        "C5:.667 C5:.333 D5:.667 D5:.333 E5:.333 G5:.334 E5:.333 C5:1 C5:.667 C5:.333 D5:.667 D5:.333 E5:1 C5:1 C5:.667 C5:.333 D5:.667 D5:.333 E5:.333 G5:.334 E5:.333 C5:1 A5:1 D5:.667 F5:.333 E5:1 C5:1",
        "C3:1 G2:1 C3:1 G2:1 C3:1 G2:1 C3:1 G2:1 C3:1 G2:1 C3:1 G2:1 F2:1 G2:1 C3:1 C3:1"),
)

/** A song the person picked from their phone. Kept in memory only: at most a minute, mono. */
object PhoneMusic {
    private const val MAX_SECONDS = 60

    /** Throws when the file holds no sound this phone can read. Run off the main thread. */
    fun read(context: Context, uri: Uri, name: String): Track {
        val pcm = decode(context, uri)
        require(pcm.size > Recorder.RATE / 2 && pcm.any { abs(it.toInt()) > 50 }) { "no sound" }
        return Track("phone", name, "Yours", 120, emptyList(), emptyList(), make = { pcm })
    }

    private fun decode(context: Context, uri: Uri): ShortArray {
        val source = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            source.setDataSource(context, uri, null)
            val index = (0 until source.trackCount).first { source.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }
            source.selectTrack(index)
            val format = source.getTrackFormat(index)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).apply { configure(format, null, null, 0); start() }
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE); var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var float = false
            var mono = ShortArray(rate * 10); var count = 0
            val info = MediaCodec.BufferInfo(); var fed = false; var idle = 0
            while (count < rate * MAX_SECONDS && idle < 500) {
                if (!fed) codec.dequeueInputBuffer(10_000).takeIf { it >= 0 }?.let { i ->
                    val n = source.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { codec.queueInputBuffer(i, 0, n, source.sampleTime, 0); source.advance() }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) codec.outputFormat.let { f ->
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                }
                if (o < 0) { idle++; continue }
                idle = 0
                val data = codec.getOutputBuffer(o)!!.order(java.nio.ByteOrder.nativeOrder())
                data.position(info.offset); data.limit(info.offset + info.size)
                val frames = info.size / (channels * if (float) 4 else 2)
                if (count + frames > mono.size) mono = mono.copyOf(maxOf(mono.size * 2, count + frames))
                repeat(frames) {
                    var sum = 0f
                    repeat(channels) { sum += if (float) data.getFloat() * 32767 else data.getShort().toFloat() }
                    mono[count++] = (sum / channels).toInt().coerceIn(-32768, 32767).toShort()
                }
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
            val n = minOf(count, rate * MAX_SECONDS); val step = rate / Recorder.RATE.toFloat()
            return ShortArray((n / step).toInt()) { i -> val x = i * step; val a = minOf(x.toInt(), n - 1); val c = minOf(a + 1, n - 1); (mono[a] + (mono[c] - mono[a]) * (x - a)).toInt().toShort() }
        } finally { codec?.release(); source.release() }
    }
}
