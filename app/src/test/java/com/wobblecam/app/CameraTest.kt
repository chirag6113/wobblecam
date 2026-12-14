package com.wobblecam.app

import com.wobblecam.app.gl.Still
import com.wobblecam.app.ui.calmest
import org.junit.Assert.*
import org.junit.Test

class CameraTest {
    private fun at(m: FloatArray, u: Float, v: Float) = (m[0] * u + m[4] * v + m[12]) to (m[1] * u + m[5] * v + m[13])

    /** A fixed 30 frames a second made the test phone's picture almost black indoors. */
    @Test fun theCameraMaySlowDownInTheDark() {
        assertEquals(5 to 30, calmest(listOf(10 to 10, 15 to 15, 15 to 20, 20 to 20, 24 to 24, 5 to 30, 30 to 30)))
        assertEquals(15 to 30, calmest(listOf(7 to 30, 15 to 30, 24 to 30, 30 to 30, 15 to 60, 60 to 60)))
        assertEquals(24 to 30, calmest(listOf(24 to 30, 30 to 30))); assertNull(calmest(listOf(15 to 15)))
    }

    /** Corners of the upright picture (y up) must come from the right corners of the camera's own picture (y down). */
    @Test fun photosEndUpUpright() {
        val topLeft = mapOf(0 to (0f to 0f), 90 to (0f to 1f), 180 to (1f to 1f), 270 to (1f to 0f))
        val topRight = mapOf(0 to (1f to 0f), 90 to (0f to 0f), 180 to (0f to 1f), 270 to (1f to 1f))
        for (turn in listOf(0, 90, 180, 270)) {
            val m = Still.matrix(turn, false); assertEquals("turn $turn", topLeft[turn], at(m, 0f, 1f)); assertEquals("turn $turn", topRight[turn], at(m, 1f, 1f))
            val selfie = Still.matrix(turn, true); assertEquals("selfie $turn", topRight[turn], at(selfie, 0f, 1f)); assertEquals("selfie $turn", topLeft[turn], at(selfie, 1f, 1f))
        }
    }
}
