package com.wobblecam.app.record

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/** A button on the sound board. The sounds are synthesised here: classic comedy effects, none copied from a clip. */
class Meme(val id: String, val label: String, private val seconds: Float, private val make: Synth.() -> Unit) {
    val pcm: ShortArray by lazy { Synth(seconds).apply(make).finish() }
}

/** With [loop] the tails wrap round to the start, so the end runs into the beginning without a gap. */
class Synth(seconds: Float, private val loop: Boolean = false) {
    private val rate = Recorder.RATE
    private val out = FloatArray((seconds * rate).toInt())
    private val rnd = Random(11)
    fun noise() = rnd.nextFloat() * 2 - 1
    fun sine(p: Float) = sin(2 * PI.toFloat() * p)
    fun saw(p: Float) = 2 * (p - floor(p)) - 1

    private inline fun place(at: Float, long: Float, value: (Float) -> Float) {
        val start = (at * rate).toInt()
        for (i in 0 until (long * rate).toInt().let { if (loop) it else minOf(it, out.size - start) }) {
            val s = i / rate.toFloat()
            out[(start + i) % out.size] += value(s) * minOf(1f, s * 400) * minOf(1f, (long - s) * 120)
        }
    }

    /** Adds one note. [pitch] and [level] get the seconds since it started; [wave] gets the running phase in cycles. */
    fun note(at: Float, long: Float, pitch: (Float) -> Float, level: (Float) -> Float, wave: (Float) -> Float = ::sine) {
        var phase = 0f
        place(at, long) { s -> phase += pitch(s) / rate; wave(phase) * level(s) }
    }

    /** Adds noise. [bright] 0..1 is how much high sound gets through; [thin] removes the low part. */
    fun hiss(at: Float, long: Float, bright: (Float) -> Float, level: (Float) -> Float, thin: Boolean = false) {
        var low = 0f; var slow = 0f
        place(at, long) { s -> low += (noise() - low) * bright(s); slow += (low - slow) * .15f; (if (thin) low - slow else low) * level(s) }
    }

    /** Softens everything so far; smaller is duller. */
    fun dull(k: Float) { var y = 0f; for (i in out.indices) { y += (out[i] - y) * k; out[i] = y } }
    fun drive(k: Float) { for (i in out.indices) out[i] = tanh(out[i] * k) }

    /** A small room made of four echoes feeding back. */
    fun room(mix: Float, tail: Float) {
        val wet = FloatArray(out.size)
        for (ms in floatArrayOf(29.7f, 37.1f, 41.1f, 53.3f)) {
            val d = (ms * rate / 1000).toInt(); val g = 10f.pow(-3 * ms / 1000 / tail); val line = FloatArray(out.size)
            for (i in out.indices) { line[i] = out[i] + if (i >= d) line[i - d] * g else 0f; if (i >= d) wet[i] += line[i - d] * .25f }
        }
        for (i in out.indices) out[i] += wet[i] * mix
    }

    fun finish(): ShortArray {
        val middle = out.average().toFloat(); for (i in out.indices) out[i] -= middle
        val peak = out.maxOf { abs(it) }.coerceAtLeast(.001f); val fade = rate / 50f
        return ShortArray(out.size) { (out[it] / peak * (if (loop) 1f else minOf(1f, (out.size - 1 - it) / fade)) * 27000).toInt().toShort() }
    }
}

object Memes {
    private fun hz(n: Int) = 440f * 2f.pow((n - 69) / 12f)
    private fun fall(k: Float): (Float) -> Float = { exp(-it * k) }

    val all = listOf(
        Meme("boom", "Boom", 2.2f) {
            note(0f, 1.6f, { 46f + 75f * exp(-it * 16) }, fall(2.6f)); hiss(0f, .25f, { .12f }, fall(18f)); drive(2.2f); room(.9f, 1.8f)
        },
        Meme("airhorn", "Air horn", 1.5f) {
            for (at in floatArrayOf(0f, .2f, .4f, .6f)) for (f in floatArrayOf(466f, 587f, 701f))
                note(at, if (at < .6f) .15f else .75f, { f * (1 - .06f * exp(-it * 40)) }, { .4f }) { saw(it) + .5f * saw(it * 1.006f) }
            drive(1.6f); dull(.5f); room(.25f, .6f)
        },
        Meme("womp", "Womp womp", 2.7f) {
            for ((i, n) in listOf(58, 57, 56, 55).withIndex()) {
                val last = i == 3
                note(i * .42f, if (last) 1.25f else .38f, { s -> hz(n) * (1 + (if (last) .03f else .008f) * sin(s * 32f)) * (if (last) 1 - s * .05f else 1f) }, { s -> minOf(1f, s * 18) * if (last) exp(-s * .9f) else .9f }) { saw(it) }
            }
            dull(.09f); room(.3f, .7f)
        },
        Meme("rimshot", "Ba dum tss", 1.9f) {
            note(0f, .3f, { 150f + 60 * exp(-it * 30) }, fall(14f)); hiss(0f, .1f, { .5f }, { .6f * exp(-it * 40) })
            note(.2f, .35f, { 105f + 50 * exp(-it * 30) }, fall(12f)); hiss(.2f, .1f, { .4f }, { .6f * exp(-it * 40) })
            hiss(.48f, 1.4f, { .95f }, { .9f * exp(-it * 3.2f) }, thin = true); note(.48f, .2f, { 70f }, fall(16f)); room(.2f, .5f)
        },
        Meme("scratch", "Record scratch", .75f) {
            hiss(0f, .7f, { .25f + .5f * abs(sin(it * 14)) }, { s -> if (s < .2f) s * 4 else exp(-(s - .2f) * 5) }, thin = true)
            note(0f, .22f, { 300f + 5200f * it }, { .35f }) { saw(it) }; note(.22f, .4f, { 1500f * exp(-it * 7) + 120 }, { .4f * exp(-it * 4) }) { saw(it) }
        },
        Meme("ding", "Ding!", 1.6f) { for ((k, a) in listOf(1f to 1f, 2.76f to .45f, 5.4f to .2f)) note(0f, 1.55f, { 1318f * k }, { a * exp(-it * (2.6f + k)) }) },
        Meme("boing", "Boing", 1f) { note(0f, .95f, { s -> 170f + 260 * s + 90f * exp(-s * 2.5f) * sin(s * 75) }, fall(3.2f)) { sine(it) + .5f * sine(it * 2) + .3f * sine(it * 3) } },
        Meme("bleep", "Bleep", .7f) { note(0f, .65f, { 1000f }, { .8f }) },
        Meme("dundun", "Dun dun dun!", 3f) {
            for ((i, root) in listOf(48, 48, 42).withIndex()) {
                for (n in intArrayOf(-12, 0, 3, 6, 12)) note(i * .5f, if (i == 2) 1.8f else .42f, { s -> hz(root + n) * (1 + .006f * sin(s * 36)) }, { s -> .4f * minOf(1f, s * 60) * exp(-s * 1.1f) }) { saw(it) + .5f * saw(it * 1.004f) }
                note(i * .5f, .5f, { 60f }, fall(7f))
            }
            dull(.22f); room(.8f, 1.6f)
        },
        Meme("crickets", "Crickets", 2.6f) {
            for (c in 0..2) for (p in 0..3) note(.1f + c * .8f + p * .06f, .042f, { 4300f }, { .8f * sin(it / .042f * PI.toFloat()) })
            for (c in 0..1) for (p in 0..2) note(.5f + c * .9f + p * .05f, .035f, { 5000f }, { .3f * sin(it / .035f * PI.toFloat()) })
        },
        Meme("quack", "Quack", .75f) {
            // A buzz through two throat-like resonances.
            for (at in floatArrayOf(0f, .34f)) note(at, .26f, { s -> 250f - 260 * s }, { s -> minOf(1f, s * 40) * exp(-s * 4) }) { p -> val c = p - floor(p); sine(c * 4.4f) * exp(-c * 3) + .8f * sine(c * 7.3f) * exp(-c * 4) }
            drive(1.8f)
        },
        Meme("cash", "Cha-ching", 1.6f) {
            hiss(0f, .07f, { .8f }, fall(30f), true); hiss(.11f, .1f, { .6f }, fall(26f), true)
            for (at in floatArrayOf(.2f, .29f)) for (f in floatArrayOf(2093f, 3140f, 4190f)) note(at, 1.25f, { f * if (at > .25f) 1.26f else 1f }, { .4f * exp(-it * 4.5f) })
        },
        Meme("slide", "Slide whistle", 1.15f) { note(0f, 1.1f, { s -> (1500f - 1080f * s) * (1 + .012f * sin(s * 45)) }, { .8f }) { sine(it) + .12f * sine(it * 2) }; hiss(0f, 1.1f, { .5f }, { .05f }) },
        Meme("drumroll", "Drum roll", 2.5f) {
            var t = 0f
            while (t < 1.85f) { val v = .25f + .4f * t / 1.85f; hiss(t, .06f, { .6f }, { v * exp(-it * 45) }); note(t, .05f, { 190f }, { v * .6f * exp(-it * 50) }); t += .038f }
            hiss(1.88f, .6f, { .95f }, { 1.1f * exp(-it * 6) }, true); note(1.88f, .3f, { 65f }, fall(9f)); room(.2f, .5f)
        },
        Meme("toot", "Toot", .95f) {
            note(0f, .9f, { s -> 92f - 34 * s + 16 * sin(s * 23) + 9 * noise() }, { s -> (.7f + .3f * sin(s * 61)) * (1 - s * .6f) }) { p -> val c = p - floor(p); exp(-c * 9) * 1.6f - .18f }
            dull(.13f); drive(1.5f)
        },
        Meme("tada", "Ta-da!", 2f) {
            for (n in intArrayOf(55, 60, 64, 67)) note(0f, .16f, { hz(n) }, { .35f }) { saw(it) }
            for (n in intArrayOf(48, 60, 64, 67, 72, 76)) note(.2f, 1.4f, { s -> hz(n) * (1 + .004f * sin(s * 34)) }, { s -> .35f * exp(-s * 1.4f) }) { saw(it) }
            dull(.3f); hiss(.2f, 1.2f, { .95f }, { .3f * exp(-it * 4) }, true); room(.5f, 1.1f)
        },
    )

    fun find(id: String) = all.find { it.id.equals(id, true) }
}
