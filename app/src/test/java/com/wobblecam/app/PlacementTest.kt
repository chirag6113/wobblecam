package com.wobblecam.app

import com.wobblecam.app.gl.Placement
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

class PlacementTest {
    private val eye = 1.25f; private val tanHalf = tan(Math.toRadians(31.0)).toFloat(); private val aspect = 9f / 16f

    /** Room-to-camera rotation for a phone facing [heading], tipped up by [pitch] and turned in the hand by [roll] (90 = its top points right). */
    private fun view(roll: Double, pitch: Double, heading: Double): FloatArray {
        val p = Math.toRadians(pitch); val h = Math.toRadians(heading); val a = Math.toRadians(roll)
        val f = doubleArrayOf(sin(h) * cos(p), sin(p), -cos(h) * cos(p))
        val r = doubleArrayOf(cos(h), 0.0, sin(h))
        val u = doubleArrayOf(-sin(h) * sin(p), cos(p), cos(h) * sin(p))
        return FloatArray(16).also { m ->
            for (i in 0..2) {
                m[i * 4] = (r[i] * cos(a) - u[i] * sin(a)).toFloat(); m[i * 4 + 1] = (r[i] * sin(a) + u[i] * cos(a)).toFloat(); m[i * 4 + 2] = -f[i].toFloat()
            }
            m[15] = 1f
        }
    }

    /** Screen position of a room point, -1..1 both ways, or null behind the camera. */
    private fun seen(m: FloatArray, x: Float, y: Float, z: Float): Pair<Float, Float>? {
        val q = y - eye; val depth = -(m[2] * x + m[6] * q + m[10] * z)
        if (depth <= 0f) return null
        return (m[0] * x + m[4] * q + m[8] * z) / depth / (tanHalf * aspect) to (m[1] * x + m[5] * q + m[9] * z) / depth / tanHalf
    }

    private fun check(roll: Double, pitch: Double, tall: Float) {
        for (heading in listOf(0.0, 130.0, 250.0)) {
            val m = view(roll, pitch, heading)
            val turn = Placement.turn(m[4], m[5], 0)
            val s = Placement.place(m, tanHalf, aspect, eye, turn)
            for ((part, y) in listOf("feet" to 0f, "head" to tall)) {
                val at = seen(m, s.x, s.lift + y, s.z)
                assertTrue("$part out of view, roll $roll pitch $pitch heading $heading: $at", at != null && abs(at.first) < 1f && abs(at.second) < 1f)
            }
        }
    }

    @Test fun characterIsInViewHoweverThePhoneIsHeld() {
        for (roll in listOf(0.0, 90.0, 180.0, 270.0, 12.0, 78.0, 45.0)) for (pitch in -20..24 step 4) check(roll, pitch.toDouble(), .75f)
    }

    @Test fun aGroupFitsToo() {
        for (roll in listOf(0.0, 90.0, 270.0)) for (pitch in -16..24 step 4) check(roll, pitch.toDouble(), 1.12f)
    }

    /** Held upright nothing changes: same spot on the floor as before. */
    @Test fun uprightStaysOnTheFloor() {
        for (pitch in listOf(0.0, -10.0, -25.0)) assertEquals(0f, Placement.place(view(0.0, pitch, 0.0), tanHalf, aspect, eye, 0).lift, 1e-3f)
        assertEquals(-2.6f, Placement.place(view(0.0, 0.0, 0.0), tanHalf, aspect, eye, 0).z, 1e-3f)
        assertEquals(-1.52f, Placement.place(view(0.0, -25.0, 0.0), tanHalf, aspect, eye, 0).z, .02f)
    }

    /** Whatever is tapped, and however the phone is held, the feet land on that very spot and never under the floor. */
    @Test fun tapPutsTheFeetThere() {
        for (roll in listOf(0.0, 90.0, 180.0, 270.0, 15.0)) for (pitch in -60..30 step 10) for (u in listOf(-.8f, 0f, .7f)) for (v in listOf(-.8f, -.3f, .2f, .6f)) {
            val m = view(roll, pitch.toDouble(), 70.0); val s = Placement.at(m, tanHalf, aspect, eye, u, v)
            assertTrue(s.lift >= 0f); val far = kotlin.math.hypot(s.x, s.z); assertTrue("$far", far in .34f..3.41f)
            if (far < .36f) continue // straight down at someone's own feet
            val feet = seen(m, s.x, s.lift, s.z); assertNotNull("roll $roll pitch $pitch tap $u $v", feet)
            assertEquals("roll $roll pitch $pitch tap $u $v", u, feet!!.first, .01f); assertEquals("roll $roll pitch $pitch tap $u $v", v, feet.second, .01f)
        }
    }

    @Test fun feetStayAboveTheButtons() {
        for (covered in listOf(.1f, .2f, .3f, .4f)) for (pitch in -20..20 step 4) {
            val m = view(0.0, pitch.toDouble(), 40.0); val s = Placement.place(m, tanHalf, aspect, eye, 0, covered)
            val feet = seen(m, s.x, s.lift, s.z)!!; assertTrue("covered $covered pitch $pitch: $feet", feet.second >= 2 * covered - 1 - 1e-3f)
        }
    }

    @Test fun turnFollowsTheHandWithoutFlickering() {
        assertEquals(0, Placement.turn(0f, 1f, 0)); assertEquals(270, Placement.turn(1f, 0f, 0)); assertEquals(90, Placement.turn(-1f, 0f, 0)); assertEquals(180, Placement.turn(0f, -1f, 0))
        assertEquals("half way keeps what it had", 0, Placement.turn(.71f, .70f, 0)); assertEquals(270, Placement.turn(.70f, .71f, 270))
        assertEquals("lying flat keeps what it had", 270, Placement.turn(.05f, .1f, 270))
    }
}
