package com.wobblecam.app

import com.wobblecam.app.gl.Anim
import com.wobblecam.app.record.FaceTracker
import com.wobblecam.app.record.MEME_TRACKS
import com.wobblecam.app.record.Memes
import com.wobblecam.app.record.Music
import com.wobblecam.app.record.TRACKS
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun facePointsMapToPreview() {
        val (x, y) = FaceTracker.toPreview(.25f, .2f, 9f / 16f, false)
        assertEquals(.25f, x, 1e-4f); assertEquals(.8f, y, 1e-4f)
        assertEquals(.75f, FaceTracker.toPreview(.25f, .2f, 9f / 16f, true).first, 1e-4f)
        // A 3:4 image is wider than the preview, so its sides are cropped away and the middle stays put.
        assertEquals(.5f, FaceTracker.toPreview(.5f, .5f, 3f / 4f, false).first, 1e-4f)
        assertTrue(FaceTracker.toPreview(0f, .5f, 3f / 4f, false).first < 0f)
    }

    @Test fun musicIsAudibleAndTheRightLength() {
        for (t in TRACKS) {
            val pcm = Music.render(t)
            assertTrue(t.id, pcm.maxOf { it.toInt() } > 8000)
            assertEquals(t.id, t.chords.size * 16 * 30.0 / t.bpm, pcm.size / 44100.0, .05) // 16 half beats per chord
        }
    }

    @Test fun memeMusicFillsWholeBars() {
        assertEquals((TRACKS + MEME_TRACKS).size, (TRACKS + MEME_TRACKS).map { it.id }.toSet().size)
        val out = System.getenv("MEME_OUT")?.let { java.io.File(it) }
        for (t in MEME_TRACKS) {
            val p = Music.pcm(t); val beats = p.size / 44100f * t.bpm / 60
            assertTrue("${t.id} is $beats beats", kotlin.math.abs(beats - Math.round(beats / 4) * 4) < .03f && beats > 7)
            assertTrue(t.id, p.maxOf { kotlin.math.abs(it.toInt()) } > 20000)
            if (out != null) java.io.File(out, "music_${t.id}.raw").writeBytes(java.nio.ByteBuffer.allocate(p.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN).also { b -> p.forEach { b.putShort(it) } }.array())
        }
    }

    @Test fun memeSoundsAreClean() {
        assertEquals(Memes.all.size, Memes.all.map { it.id }.toSet().size)
        val out = System.getenv("MEME_OUT")?.let { java.io.File(it) } // set it to listen to the raw 44.1 kHz mono sounds
        for (m in Memes.all) {
            val p = m.pcm
            assertTrue(m.id, p.maxOf { kotlin.math.abs(it.toInt()) } in 20000..27100)
            assertTrue("${m.id} ends quietly", kotlin.math.abs(p.last().toInt()) < 200)
            assertTrue("${m.id} has no offset", kotlin.math.abs(p.average()) < 600)
            if (out != null) java.io.File(out, "${m.id}.raw").writeBytes(java.nio.ByteBuffer.allocate(p.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN).also { b -> p.forEach { b.putShort(it) } }.array())
        }
    }

    @Test fun everyMoveHasASound() = Anim.entries.filter { it != Anim.IDLE }.forEach {
        assertTrue(it.name, com.wobblecam.app.record.Sounds.forMove(it)!!.maxOf { v -> v.toInt() } > 4000)
    }
}
