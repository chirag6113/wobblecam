package com.wobblecam.app.gl

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class Anim(val label: String) { IDLE("Idle"), DANCE("Dance"), WAVE("Wave"), JUMP("Jump"), SPIN("Spin"), FLIP("Flip"), FLY("Fly") }

enum class Shape { BALL, BOX, TUBE, CONE }

/** A coloured primitive. Characters face +Z, stand on y = 0 and are about one unit tall. */
class Part(
    val shape: Shape, val color: Int,
    val x: Float, val y: Float, val z: Float,
    val sx: Float, val sy: Float, val sz: Float,
    val rx: Float = 0f, val rz: Float = 0f, val gloss: Float = .25f,
)

class Pose { var rx = 0f; var ry = 0f; var rz = 0f; var tx = 0f; var ty = 0f; var sy = 1f
    fun reset() { rx = 0f; ry = 0f; rz = 0f; tx = 0f; ty = 0f; sy = 1f }
}

class Joint(val name: String, val x: Float, val y: Float, val z: Float, val parts: List<Part>, val kids: List<Joint> = emptyList()) {
    val pose = Pose()
    fun walk(visit: (Joint) -> Unit) { visit(this); kids.forEach { it.walk(visit) } }
}

class Character(val id: String, val root: Joint) {
    private val joints = HashMap<String, Joint>().also { map -> root.walk { map[it.name] = it } }
    private inline fun j(name: String, f: Pose.() -> Unit) { joints[name]?.pose?.f() }

    /** @param t seconds since the animation started, @param clock free-running seconds, @param walk 0..1 joystick amount */
    fun animate(anim: Anim, t: Float, clock: Float, walk: Float, stride: Float = clock * 10f) {
        joints.values.forEach { it.pose.reset() }
        // Always-on life: breathing, tail, ears, wobbling tube segments.
        j("body") { sy = 1f + .018f * s(clock * 2.4f) }
        j("head") { ry = 7f * s(clock * .9f); rz = 3f * s(clock * 1.3f) }
        j("armL") { rz = 14f + 3f * s(clock * 2.4f) }
        j("armR") { rz = -14f - 3f * s(clock * 2.4f) }
        j("tail") { ry = 24f * s(clock * 7f) }
        j("earL") { rz = 5f * s(clock * 2f) }
        j("earR") { rz = -5f * s(clock * 2f) }
        val sway = if (anim == Anim.DANCE) 13f else 6f
        for (i in 0..5) j("seg$i") { rz = sway * s(clock * 4.2f - i * 1.1f); rx = sway * .4f * s(clock * 3.1f - i * .6f) }

        if (walk > .05f) {
            val p = stride
            if (walk > RUN_FROM) j("body") { rx = 12f } // lean into a run
            j("legL") { rx = 38f * walk * s(p) }
            j("legR") { rx = -38f * walk * s(p) }
            j("armL") { rx = -34f * walk * s(p) }
            j("armR") { rx = 34f * walk * s(p) }
            j("body") { ty += .035f * walk * abs(s(p)); rz += 4f * walk * s(p) }
        }
        for (i in 0..3) j("wheel$i") { rx = if (walk > .05f || anim == Anim.SPIN) if (walk > .05f) stride * 60f % 360f else clock * 900f % 360f else 0f }

        when (anim) {
            Anim.IDLE -> Unit
            Anim.DANCE -> {
                val b = t * 2f * PI.toFloat() // one sway per second, two bounces
                j("root") { tx = .07f * s(b); ty = .05f * abs(s(b)); ry = 16f * s(b * .5f) }
                j("body") { rz += 10f * s(b) }
                j("head") { rz = -12f * s(b); ry = 0f }
                j("armL") { rz = 85f + 60f * s(b) }
                j("armR") { rz = -85f + 60f * s(b) }
                j("legL") { rx = 22f * maxOf(0f, s(b)) }
                j("legR") { rx = 22f * maxOf(0f, -s(b)) }
            }
            Anim.WAVE -> { j("armR") { rz = -145f + 24f * s(t * 11f) }; j("head") { rz = 9f }; j("body") { rz += -3f } }
            Anim.JUMP -> {
                val c = (t % .95f) / .95f
                if (c < .25f) j("body") { sy = 1f - .22f * s(c / .25f * PI.toFloat()) }
                else {
                    val a = (c - .25f) / .75f
                    j("root") { ty = 1.7f * a * (1f - a) }
                    j("armL") { rz = 14f + 120f * s(a * PI.toFloat()) }
                    j("armR") { rz = -14f - 120f * s(a * PI.toFloat()) }
                }
            }
            Anim.SPIN -> { j("root") { ry = t * 420f % 360f; ty = .03f * abs(s(t * 8f)) }; j("armL") { rz = 82f }; j("armR") { rz = -82f } }
            Anim.FLIP -> {
                val c = (t % 1.5f) / 1.5f
                if (c > .3f && c < .9f) { val a = (c - .3f) / .6f; j("root") { ty = 2.6f * a * (1f - a); rx = -360f * a } }
                else j("body") { sy = 1f - .15f * abs(s(c * 10f)) }
            }
            Anim.FLY -> j("root") { val up = minOf(1f, t / 1.2f); ty = up * (.55f + .06f * s(t * 2.2f)); rz = up * 7f * s(t * 1.7f); rx = -8f * up }
        }
    }
    private fun s(v: Float) = sin(v)
}

/** Joystick amount where walking turns into running. */
const val RUN_FROM = .65f

private const val WHITE = 0xFFFFFF
private const val BLACK = 0x17121F
private fun ball(c: Int, x: Float, y: Float, z: Float, sx: Float, sy: Float = sx, sz: Float = sx, rx: Float = 0f, rz: Float = 0f, gloss: Float = .25f) =
    Part(Shape.BALL, c, x, y, z, sx, sy, sz, rx, rz, gloss)

private fun eyes(dx: Float, y: Float, z: Float, r: Float): List<Part> = listOf(-dx, dx).flatMap { x ->
    listOf(
        ball(WHITE, x, y, z, r, r * 1.1f, r * .6f, gloss = .8f),
        ball(BLACK, x * .94f, y, z + r * .42f, r * .56f, r * .64f, r * .32f, gloss = 1f),
        ball(WHITE, x * .94f + r * .18f, y + r * .26f, z + r * .7f, r * .17f),
    )
}

private fun biped(
    id: String, skin: Int, belly: Int, limb: Int = skin, foot: Int = limb,
    headR: Float = .21f, bodyW: Float = .18f, bodyH: Float = .21f,
    head: List<Part>, headKids: List<Joint> = emptyList(), bodyParts: List<Part> = emptyList(), bodyKids: List<Joint> = emptyList(),
): Character {
    fun arm(n: String, x: Float) = Joint(n, x, .3f, 0f, listOf(ball(limb, 0f, -.09f, 0f, .05f, .125f, .05f), ball(limb, 0f, -.19f, .01f, .058f)))
    fun leg(n: String, x: Float) = Joint(n, x, .2f, 0f, listOf(ball(limb, 0f, -.07f, 0f, .065f, .12f, .065f), ball(foot, 0f, -.16f, .035f, .075f, .045f, .105f)))
    val body = Joint(
        "body", 0f, .2f, 0f,
        listOf(ball(skin, 0f, .17f, 0f, bodyW, bodyH, bodyW * .9f), ball(belly, 0f, .155f, bodyW * .28f, bodyW * .76f, bodyH * .8f, bodyW * .7f)) + bodyParts,
        listOf(
            arm("armL", bodyW * .88f), arm("armR", -bodyW * .88f),
            Joint("head", 0f, .35f, 0f, listOf(ball(skin, 0f, headR * .85f, 0f, headR, headR * .94f, headR * .92f)) + head, headKids),
        ) + bodyKids,
    )
    return Character(id, Joint("root", 0f, 0f, 0f, emptyList(), listOf(leg("legL", .09f), leg("legR", -.09f), body)))
}

private fun pup() = biped(
    "pup", 0xF2A65A, 0xFFE9CC,
    head = eyes(.085f, .23f, .155f, .052f) + listOf(
        ball(0xFFE9CC, 0f, .125f, .17f, .105f, .075f, .085f),
        ball(BLACK, 0f, .165f, .25f, .036f, .027f, .025f, gloss = 1f),
        ball(0xFF6B8A, 0f, .07f, .225f, .036f, .05f, .018f, rx = 20f),
    ),
    headKids = listOf(
        Joint("earL", .15f, .32f, 0f, listOf(ball(0xA8632B, .05f, -.08f, .01f, .055f, .13f, .035f, rz = 18f))),
        Joint("earR", -.15f, .32f, 0f, listOf(ball(0xA8632B, -.05f, -.08f, .01f, .055f, .13f, .035f, rz = -18f))),
    ),
    bodyParts = listOf(ball(0xE5484D, 0f, .33f, 0f, .12f, .03f, .115f), ball(0xFFD25C, 0f, .3f, .12f, .03f, gloss = 1f)),
    bodyKids = listOf(Joint("tail", 0f, .08f, -.14f, listOf(ball(0xF2A65A, 0f, .06f, -.07f, .035f, .11f, .035f, rx = -40f)))),
)

private fun penguin() = biped(
    "penguin", 0x2B3163, WHITE, foot = 0xFF9F2E, headR = .19f, bodyW = .21f, bodyH = .24f,
    head = listOf(ball(WHITE, 0f, .13f, .05f, .15f, .13f, .14f)) + eyes(.062f, .19f, .155f, .04f) +
        listOf(Part(Shape.CONE, 0xFF9F2E, 0f, .125f, .16f, .05f, .1f, .035f, rx = 90f), ball(0xFF9FB0, .11f, .115f, .145f, .026f, .018f, .012f), ball(0xFF9FB0, -.11f, .115f, .145f, .026f, .018f, .012f)),
    bodyParts = listOf(ball(0x5CC8FF, 0f, .335f, 0f, .16f, .04f, .15f), ball(0x5CC8FF, .1f, .23f, .16f, .035f, .1f, .025f, rz = 10f)),
)

private fun alien() = biped(
    "alien", 0x8FE35F, 0xD6FFB8, headR = .25f, bodyW = .14f, bodyH = .18f,
    head = eyes(.125f, .2f, .17f, .05f) + eyes(0f, .31f, .165f, .062f).take(3) + listOf(
        ball(0x3C6B22, 0f, .085f, .2f, .06f, .018f, .02f),
        Part(Shape.TUBE, 0x6FBF45, .1f, .4f, 0f, .012f, .14f, .012f, rz = -18f), ball(0xFF6BD6, .145f, .55f, 0f, .038f, gloss = 1f),
        Part(Shape.TUBE, 0x6FBF45, -.1f, .4f, 0f, .012f, .14f, .012f, rz = 18f), ball(0xFF6BD6, -.145f, .55f, 0f, .038f, gloss = 1f),
    ),
)

private fun dino() = biped(
    "dino", 0x2FB98A, 0xFFF0B8, bodyW = .2f, bodyH = .22f,
    head = eyes(.1f, .27f, .13f, .05f) + listOf(
        ball(0x2FB98A, 0f, .12f, .16f, .13f, .085f, .12f), ball(BLACK, .04f, .165f, .265f, .01f), ball(BLACK, -.04f, .165f, .265f, .01f),
        Part(Shape.CONE, WHITE, .06f, .075f, .245f, .018f, .04f, .018f, rx = 180f), Part(Shape.CONE, WHITE, -.06f, .075f, .245f, .018f, .04f, .018f, rx = 180f),
    ) + listOf(.36f to .02f, .3f to -.12f, .18f to -.18f).map { (y, z) -> Part(Shape.CONE, 0xFF8A4C, 0f, y, z, .03f, .1f, .05f, rx = z * 320f) },
    bodyParts = listOf(Part(Shape.CONE, 0xFF8A4C, 0f, .22f, -.16f, .03f, .1f, .05f, rx = -75f)),
    bodyKids = listOf(Joint("tail", 0f, .06f, -.12f, listOf(ball(0x2FB98A, 0f, 0f, -.09f, .09f, .08f, .16f), ball(0x2FB98A, 0f, .03f, -.22f, .05f, .045f, .11f, rx = -20f)))),
)

private fun cactus(): Character {
    val g = 0x3FAE5A
    fun arm(n: String, d: Float) = Joint(n, d * .13f, .32f, 0f, listOf(ball(g, 0f, -.07f, 0f, .05f, .11f, .05f), ball(g, d * .03f, -.16f, 0f, .05f, .06f, .05f)))
    val spikes = (0 until 14).map { i -> val a = i * 2.4f; ball(0xF7FFD9, .15f * sin(a), .06f + i * .034f, .15f * kotlin.math.cos(a), .009f, .009f, .02f) }
    return Character("cactus", Joint("root", 0f, 0f, 0f, listOf(Part(Shape.TUBE, 0xD9713C, 0f, 0f, 0f, .16f, .2f, .16f), Part(Shape.TUBE, 0xE98650, 0f, .17f, 0f, .19f, .06f, .19f)), listOf(
        Joint("body", 0f, .2f, 0f, listOf(ball(g, 0f, .26f, 0f, .16f, .32f, .16f)) + spikes + eyes(.06f, .36f, .125f, .045f) +
            listOf(ball(BLACK, 0f, .265f, .15f, .035f, .022f, .015f), ball(0xFF8FC7, .02f, .59f, 0f, .06f, .035f, .06f), ball(0xFFD25C, .02f, .62f, 0f, .025f)),
            listOf(arm("armL", 1f), arm("armR", -1f))))))
}

private fun snowman(): Character {
    val snow = 0xF4FAFF
    fun arm(n: String, d: Float) = Joint(n, d * .17f, .4f, 0f, listOf(Part(Shape.TUBE, 0x7A4B2A, 0f, -.22f, 0f, .012f, .22f, .012f), ball(0xE5484D, 0f, -.22f, 0f, .04f)))
    return Character("snowman", Joint("root", 0f, 0f, 0f, emptyList(), listOf(
        Joint("body", 0f, 0f, 0f, listOf(ball(snow, 0f, .2f, 0f, .24f, .21f, .24f), ball(snow, 0f, .45f, 0f, .18f, .16f, .18f), ball(BLACK, 0f, .5f, .165f, .018f), ball(BLACK, 0f, .43f, .178f, .018f),
            ball(0xE5484D, 0f, .575f, 0f, .14f, .035f, .14f), ball(0xE5484D, .08f, .49f, .15f, .03f, .09f, .02f, rz = 8f)),
            listOf(arm("armL", 1f), arm("armR", -1f), Joint("head", 0f, .58f, 0f,
                listOf(ball(snow, 0f, .12f, 0f, .145f), Part(Shape.CONE, 0xFF8A2E, 0f, .12f, .13f, .026f, .13f, .026f, rx = 90f),
                    Part(Shape.TUBE, 0x2B3163, 0f, .22f, 0f, .16f, .022f, .16f), Part(Shape.TUBE, 0x2B3163, 0f, .24f, 0f, .1f, .15f, .1f), Part(Shape.TUBE, 0xFF6B5E, 0f, .245f, 0f, .104f, .035f, .104f)) + eyes(.055f, .165f, .115f, .03f)))))))
}

private fun noodle(): Character {
    val c = intArrayOf(0x2FA8FF, 0x2FA8FF, 0xFFD23C, 0xFFD23C, 0x2FA8FF, 0x2FA8FF)
    fun arm(n: String, d: Float) = Joint(n, d * .08f, .06f, 0f, listOf(ball(0xFFD23C, 0f, -.13f, 0f, .036f, .16f, .036f), ball(0xFF6B5E, 0f, -.28f, 0f, .045f)))
    fun seg(i: Int): Joint = Joint("seg$i", 0f, if (i == 0) .1f else .155f, 0f,
        listOf(ball(c[i], 0f, .08f, 0f, .095f, .115f, .095f, gloss = .6f)) +
            if (i == 5) eyes(.045f, .1f, .075f, .038f) + ball(BLACK, 0f, .03f, .09f, .045f, .024f, .012f) + listOf(-.05f, 0f, .05f).map { ball(0xFF6B5E, it, .22f, 0f, .02f, .07f, .02f, rz = -it * 500f) } else emptyList(),
        if (i == 5) emptyList() else listOf(seg(i + 1)) + if (i == 3) listOf(arm("armL", 1f), arm("armR", -1f)) else emptyList())
    return Character("noodle", Joint("root", 0f, 0f, 0f, listOf(Part(Shape.TUBE, 0x2B3163, 0f, 0f, 0f, .15f, .1f, .15f)), listOf(seg(0))))
}

private fun car(): Character {
    val c = 0xFF4F5E
    fun wheel(i: Int, x: Float, z: Float) = Joint("wheel$i", x, .1f, z, listOf(Part(Shape.TUBE, 0x262338, .04f, 0f, 0f, .1f, .08f, .1f, rz = 90f), Part(Shape.BOX, 0xFFD25C, 0f, 0f, 0f, .045f, .05f, .05f, gloss = .9f), Part(Shape.BOX, 0xE9E6F5, 0f, 0f, 0f, .043f, .075f, .016f)))
    return Character("car", Joint("root", 0f, 0f, 0f, emptyList(), listOf(
        Joint("body", 0f, .08f, 0f, listOf(
            Part(Shape.BOX, c, 0f, .12f, 0f, .24f, .1f, .43f, gloss = .9f), Part(Shape.BOX, 0x9FE3FF, 0f, .26f, -.05f, .18f, .1f, .2f, gloss = 1f), Part(Shape.BOX, c, 0f, .35f, -.06f, .17f, .025f, .17f, gloss = .9f),
            Part(Shape.BOX, WHITE, 0f, .215f, .1f, .05f, .012f, .33f), Part(Shape.BOX, 0x262338, 0f, .05f, .41f, .2f, .03f, .035f), Part(Shape.BOX, 0x2B3163, 0f, .33f, -.4f, .22f, .014f, .05f),
            Part(Shape.BOX, 0x2B3163, .14f, .26f, -.39f, .014f, .07f, .03f), Part(Shape.BOX, 0x2B3163, -.14f, .26f, -.39f, .014f, .07f, .03f)) + eyes(.13f, .16f, .41f, .06f)),
        wheel(0, .22f, .26f), wheel(1, -.22f, .26f), wheel(2, .22f, -.26f), wheel(3, -.22f, -.26f))))
}

fun buildCharacter(id: String): Character = when (id) {
    "pup" -> pup(); "penguin" -> penguin(); "alien" -> alien(); "dino" -> dino()
    "cactus" -> cactus(); "snowman" -> snowman(); "noodle" -> noodle(); "car" -> car()
    else -> error("Unknown character $id")
}
