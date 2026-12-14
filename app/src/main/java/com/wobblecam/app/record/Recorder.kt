package com.wobblecam.app.record

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.util.Log
import android.view.Surface
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Encodes whatever is drawn on [surface], plus mic and/or music, into an MP4 that players turn by [turn] degrees. Use once. */
class Recorder private constructor(private val file: File, val width: Int, val height: Int, /** The picture has to be drawn on its side, a quarter turn anticlockwise. */ val lying: Boolean, turn: Int, private val mic: Boolean, private val music: ShortArray?) {
    private val video: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val audio: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    val surface: Surface

    private val lock = Any()
    private val ready = CountDownLatch(2)
    private var started = false
    @Volatile private var stopping = false
    @Volatile private var failed = false
    private var startNs = 0L
    private val threads = ArrayList<Thread>()
    private class Playing(val pcm: ShortArray) { var at = 0 }
    private val sounds = java.util.concurrent.CopyOnWriteArrayList<Playing>()

    /** Mixes a one-shot sound into the recording from now. */
    fun addSound(pcm: ShortArray) { sounds += Playing(pcm) }

    init {
        muxer.setOrientationHint((turn + if (lying) 90 else 0) % 360)
        video.configure(
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, if (minOf(width, height) >= 1080) 16_000_000 else 8_000_000); setInteger(MediaFormat.KEY_FRAME_RATE, 30); setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                // Says which colours these are, so every player shows them the same way.
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709); setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED); setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
        )
        surface = video.createInputSurface()
        audio.configure(
            MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000); setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK * 4)
            }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
        )
    }

    fun start() {
        startNs = System.nanoTime()
        video.start(); audio.start()
        threads += thread(name = "rec-video") { guard { drain(video) { it - startNs / 1000 } } }
        threads += thread(name = "rec-audio-out") { guard { drain(audio) { it } } }
        threads += thread(name = "rec-audio-in") { guard { feedAudio() } }
    }

    /** Call after the renderer has stopped drawing to [surface]. Blocks briefly. Returns the file, or null if nothing usable was recorded. */
    fun stop(): File? {
        stopping = true
        runCatching { video.signalEndOfInputStream() }.onFailure { failed = true }
        threads.forEach { it.join(4000) }
        val ok = started && !failed
        val closed = runCatching { if (started) muxer.stop() }.isSuccess
        runCatching { muxer.release() }
        for (c in listOf(video, audio)) { runCatching { c.stop() }; runCatching { c.release() } }
        surface.release()
        if (ok && closed && file.length() > 0) return file
        file.delete()
        return null
    }

    private fun guard(block: () -> Unit) = try { block() } catch (e: Exception) { Log.e("Recorder", "Recording failed", e); failed = true; stopping = true }

    private fun drain(codec: MediaCodec, toUs: (Long) -> Long) {
        val info = MediaCodec.BufferInfo(); var track = -1; var last = -1L
        while (true) {
            val i = codec.dequeueOutputBuffer(info, 10_000)
            if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                synchronized(lock) { track = muxer.addTrack(codec.outputFormat); ready.countDown(); if (ready.count == 0L) { muxer.start(); started = true } }
                check(ready.await(4, TimeUnit.SECONDS)) { "The other track never started" }
            } else if (i >= 0) {
                val buf = codec.getOutputBuffer(i)!!
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && track >= 0) {
                    info.presentationTimeUs = maxOf(toUs(info.presentationTimeUs), last + 1, 0)
                    last = info.presentationTimeUs
                    synchronized(lock) { muxer.writeSampleData(track, buf, info) }
                }
                codec.releaseOutputBuffer(i, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            } else if (failed) return
        }
    }

    @SuppressLint("MissingPermission") // [mic] is only true once the permission is granted
    private fun feedAudio() {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val input = if (mic) runCatching {
            AudioRecord(MediaRecorder.AudioSource.CAMCORDER, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, CHUNK * 8))
                .also { check(it.state == AudioRecord.STATE_INITIALIZED); it.startRecording() }
        }.getOrNull() else null
        val pcm = ShortArray(CHUNK); var written = 0L
        try {
            while (true) {
                val end = stopping
                val n = input?.read(pcm, 0, CHUNK) ?: 0
                if (n < CHUNK) {
                    pcm.fill(0, n.coerceAtLeast(0))
                    // No mic: keep pace with the wall clock.
                    val aheadMs = written * 1000 / RATE - (System.nanoTime() - startNs) / 1_000_000
                    if (aheadMs > 0) Thread.sleep(aheadMs)
                }
                if (music != null) for (k in 0 until CHUNK) {
                    val m = music[((written + k) % music.size).toInt()] * if (input != null) .55f else .9f
                    pcm[k] = (pcm[k] + m).toInt().coerceIn(-32768, 32767).toShort()
                }
                for (s in sounds) {
                    for (k in 0 until minOf(CHUNK, s.pcm.size - s.at)) pcm[k] = (pcm[k] + s.pcm[s.at + k] * .7f).toInt().coerceIn(-32768, 32767).toShort()
                    s.at += CHUNK
                    if (s.at >= s.pcm.size) sounds -= s
                }
                val i = audio.dequeueInputBuffer(200_000)
                if (i >= 0) {
                    audio.getInputBuffer(i)!!.apply { clear(); asShortBuffer().put(pcm) }
                    audio.queueInputBuffer(i, 0, CHUNK * 2, written * 1_000_000 / RATE, if (end) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    written += CHUNK
                    if (end) return
                } else if (failed) return
            }
        } finally { input?.run { runCatching { stop() }; release() } }
    }

    companion object {
        const val RATE = 44100; private const val CHUNK = 1024

        private fun can(w: Int, h: Int) = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { c ->
                c.isEncoder && c.isHardwareAccelerated && MediaFormat.MIMETYPE_VIDEO_AVC in c.supportedTypes && c.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities.areSizeAndRateSupported(w, h, 30.0)
            }
        }.getOrDefault(false)
        private val upright by lazy { can(1080, 1920) }

        /** Whether this phone can make 1080p videos at 30 frames a second without its processor doing all the work. Many only can with the long side down. */
        val sharpPossible by lazy { upright || can(1920, 1080) }

        /** 1080p when [sharp], or 720p if that is what the phone can do. */
        fun create(file: File, sharp: Boolean, turn: Int, mic: Boolean, music: ShortArray?): Recorder =
            if (!sharp) Recorder(file, 720, 1280, false, turn, mic, music)
            else runCatching { if (upright) Recorder(file, 1080, 1920, false, turn, mic, music) else Recorder(file, 1920, 1080, true, turn, mic, music) }.getOrElse { file.delete(); Recorder(file, 720, 1280, false, turn, mic, music) }
    }
}
