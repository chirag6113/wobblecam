package com.wobblecam.app

import com.wobblecam.app.gl.Anim
import com.wobblecam.app.gl.buildCharacter
import com.wobblecam.app.record.FaceTracker
import com.wobblecam.app.record.Music
import com.wobblecam.app.record.TRACKS
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun everyFilterHasAWorkingModel() {
        assertEquals(FILTERS.size, FILTERS.map { it.id }.toSet().size)
        for (f in FILTERS) (f.effect as? Effect.Character)?.let { e ->
            val c = buildCharacter(e.id)
            for (a in Anim.entries) for (i in 0..60) {
                c.animate(a, i * .05f, i * .05f, if (i % 2 == 0) 1f else 0f)
                c.root.walk { j -> val p = j.pose; assertTrue("${e.id} $a", listOf(p.rx, p.ry, p.rz, p.tx, p.ty, p.sy).all { it.isFinite() } && p.sy > .3f) }
            }
        }
    }

    @Test fun everyCategoryHasFilters() = (Category.entries - Category.MINE).forEach { assertTrue(it.label, filtersIn(it).isNotEmpty()) }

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

    @Test fun everyMoveHasASound() = Anim.entries.filter { it != Anim.IDLE }.forEach {
        assertTrue(it.name, com.wobblecam.app.record.Sounds.forMove(it)!!.maxOf { v -> v.toInt() } > 4000)
    }
}
