package com.wobblecam.app.gl

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Where a character stands: [x] and [z] on the floor around the phone, [lift] above it. */
class Spot(val x: Float, val z: Float, val lift: Float)

/**
 * Works out where to stand a character so it can be seen. Plain maths, so it can be tested without a phone.
 * View matrices are rotation first: their rows are the screen's right, the screen's top and "towards you", in the room.
 */
object Placement {
    /**
     * Quarter turns, clockwise in degrees, that make the picture upright. [upX], [upY] is the way up in the room as seen
     * on the portrait screen. Keeps [now] while the phone lies flat or is held half way between two.
     */
    fun turn(upX: Float, upY: Float, now: Int): Int {
        if (hypot(upX, upY) < .35f) return now
        val a = (Math.toDegrees(atan2(-upX, upY).toDouble()).toFloat() + 360f) % 360f
        val off = abs((a - now + 540f) % 360f - 180f)
        return if (off < 55f) now else (Math.round(a / 90f) * 90) % 360
    }

    /** Which way on the portrait screen is up for someone holding the phone at [turn]. */
    fun upOnScreen(turn: Int): Pair<Float, Float> = when (turn) { 90 -> -1f to 0f; 180 -> 0f to -1f; 270 -> 1f to 0f; else -> 0f to 1f }

    /** How far down the picture feet may be, when buttons cover the lowest [covered] part of it. */
    private fun lowest(covered: Float) = min(.82f, 1 - 2 * covered).coerceAtLeast(.2f)

    /** On the floor, 42% of the way down the picture when upright. On its side the picture is less tall, so lower down and, if need be, lifted. */
    fun place(view: FloatArray, tanHalf: Float, aspect: Float, eye: Float, turn: Int, covered: Float = 0f): Spot {
        val (hx, hz) = ahead(view, turn)
        val down = Down(view, tanHalf, aspect)
        val k = mix(.7f, min(.42f, lowest(covered) - .08f), down.upright)
        val dy = down.y(k); val along = down.x(k) * hx + down.z(k) * hz
        val dist = (if (dy < -.05f) eye / -dy * along else 2.4f).coerceIn(.5f, if (covered > 0f && turn == 0) 2.9f else 2.6f)
        return Spot(hx * dist, hz * dist, lift(view, tanHalf, aspect, eye, turn, dist, covered))
    }

    /** How far above the floor something [dist] away has to be for its feet to show. 0 when the floor there is in the picture. */
    fun lift(view: FloatArray, tanHalf: Float, aspect: Float, eye: Float, turn: Int, dist: Float, covered: Float = 0f): Float {
        val (hx, hz) = ahead(view, turn)
        val down = Down(view, tanHalf, aspect)
        val k = mix(.74f, if (turn == 0) lowest(covered) else .82f, down.upright)
        val along = down.x(k) * hx + down.z(k) * hz
        return if (along < .05f) 0f else max(0f, eye + down.y(k) / along * dist)
    }

    /**
     * Feet exactly where someone tapped. [u] and [v] are the place in the picture, -1 to 1, right and up. On the floor when
     * the floor is there and not too far off; otherwise as high as it takes, which is what a table or a shelf needs.
     */
    fun at(view: FloatArray, tanHalf: Float, aspect: Float, eye: Float, u: Float, v: Float): Spot {
        val a = u * tanHalf * aspect; val b = v * tanHalf
        val x = -view[2] + view[0] * a + view[1] * b; val y = -view[6] + view[4] * a + view[5] * b; val z = -view[10] + view[8] * a + view[9] * b
        val level = hypot(x, z).coerceAtLeast(1e-3f)
        val floor = if (y < 0f) eye / -y * level else Float.MAX_VALUE
        val dist = floor.coerceIn(NEAR, FAR)
        return Spot(x / level * dist, z / level * dist, if (floor <= FAR) 0f else max(0f, eye + y / level * dist))
    }
    private const val NEAR = .35f
    private const val FAR = 3.4f

    /** Level direction the camera faces; looking straight down, the way the top of the picture points. */
    fun ahead(view: FloatArray, turn: Int): Pair<Float, Float> {
        var x = -view[2]; var z = -view[10]
        if (hypot(x, z) < .25f) { val (ux, uy) = upOnScreen(turn); x = view[0] * ux + view[1] * uy; z = view[8] * ux + view[9] * uy }
        val l = hypot(x, z).coerceAtLeast(1e-4f)
        return x / l to z / l
    }

    private fun mix(side: Float, upright: Float, k: Float) = side + (upright - side) * k

    /** The line from the middle of the picture towards the floor, whichever edge of the screen that is. */
    private class Down(private val v: FloatArray, tanHalf: Float, aspect: Float) {
        private val sx: Float; private val sy: Float
        /** 1 when the picture is tall, 0 when it lies on its side. */
        val upright: Float
        init {
            val l = hypot(v[4], v[5])
            val x = if (l < .1f) 0f else -v[4] / l; val y = if (l < .1f) -1f else -v[5] / l
            // How far it is to the edge of the picture that way.
            val edge = min(if (abs(x) < 1e-3f) 99f else tanHalf * aspect / abs(x), if (abs(y) < 1e-3f) 99f else tanHalf / abs(y)).coerceAtMost(tanHalf)
            sx = x * edge; sy = y * edge
            upright = ((edge / tanHalf - aspect) / (1f - aspect)).coerceIn(0f, 1f)
        }
        fun x(k: Float) = -v[2] + (v[0] * sx + v[1] * sy) * k
        fun y(k: Float) = -v[6] + (v[4] * sx + v[5] * sy) * k
        fun z(k: Float) = -v[10] + (v[8] * sx + v[9] * sy) * k
    }
}
