package com.wobblecam.app.notify

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Draws the wide picture: the character in its pose, a backdrop in its own colour, and what it has to say. */
object NoteArt {
    const val W = 1080; const val H = 540

    fun card(pal: Bitmap, color: Int, shout: String, look: Int): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { out ->
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val deep = ColorUtils.blendARGB(color, Color.BLACK, .28f)
        p.shader = LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), ColorUtils.blendARGB(color, Color.WHITE, .12f), deep, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p); p.shader = null
        backdrop(c, p, look)
        // As big as the pose allows: a flip or a wide wave needs more room than standing still.
        val box = outline(pal); val k = min(492f / box.height(), 540f / box.width())
        val x = (W - 296f).coerceAtMost(W - 20 - box.width() * k / 2); val y = H - 20f
        p.color = Color.WHITE
        val l = x - box.exactCenterX() * k; val t = y - box.bottom * k
        c.drawBitmap(pal, null, RectF(l, t, l + pal.width * k, t + pal.height * k), p)
        bubble(c, p, shout, deep)
    }

    /** The part of the picture that has something in it, shadow included. */
    private fun outline(b: Bitmap): Rect {
        val row = IntArray(b.width); val box = Rect(b.width, b.height, 0, 0)
        for (y in 0 until b.height) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            val first = row.indexOfFirst { it ushr 24 > 40 }; if (first < 0) continue
            box.union(first, y, row.indexOfLast { it ushr 24 > 40 } + 1, y + 1)
        }
        return if (box.width() > 8 && box.height() > 8) box else Rect(0, 0, b.width, b.height)
    }

    /** Round picture next to the text: the top of the character on its own colour. */
    fun badge(pal: Bitmap, color: Int): Bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also { out ->
        val c = Canvas(out); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.clipPath(Path().apply { addCircle(96f, 96f, 96f, Path.Direction.CW) })
        c.drawColor(color); c.drawBitmap(pal, null, RectF(-30f, -2f, 222f, 250f), p)
    }

    private fun backdrop(c: Canvas, p: Paint, look: Int) {
        val r = Random(look * 31 + 7); val x0 = W * .74f; val y0 = H * .55f
        p.color = Color.argb(46, 255, 255, 255)
        when (look % 6) {
            0 -> for (i in 0 until 14) { // rays
                val a = i * 2 * PI / 14 + look; val b = a + PI / 14
                c.drawPath(Path().apply { moveTo(x0, y0); lineTo(x0 + 1300 * cos(a).toFloat(), y0 + 1300 * sin(a).toFloat()); lineTo(x0 + 1300 * cos(b).toFloat(), y0 + 1300 * sin(b).toFloat()); close() }, p)
            }
            1 -> for (y in 0..6) for (x in 0..13) c.drawCircle(x * 88f + if (y % 2 == 0) 0f else 44f, y * 90f, 10f + x * 1.8f, p) // dots
            2 -> { p.style = Paint.Style.STROKE; p.strokeWidth = 34f; for (i in 1..9) c.drawCircle(x0, y0, i * 92f, p); p.style = Paint.Style.FILL } // rings
            3 -> for (i in -6..14) c.drawPath(Path().apply { val x = i * 120f; moveTo(x, 0f); lineTo(x + 58, 0f); lineTo(x + 58 + 320, H.toFloat()); lineTo(x + 320, H.toFloat()); close() }, p) // stripes
            4 -> repeat(34) { star(c, p, r.nextFloat() * W, r.nextFloat() * H, 12f + r.nextFloat() * 26, r.nextFloat() * 6) } // stars
            else -> repeat(46) { c.save(); c.rotate(r.nextFloat() * 180, r.nextFloat() * W, r.nextFloat() * H); val x = r.nextFloat() * W; val y = r.nextFloat() * H; c.drawRoundRect(x, y, x + 34, y + 14, 7f, 7f, p); c.restore() } // confetti
        }
    }

    private fun star(c: Canvas, p: Paint, x: Float, y: Float, size: Float, turn: Float) = c.drawPath(Path().apply {
        for (i in 0 until 10) { val a = turn + i * PI.toFloat() / 5; val d = if (i % 2 == 0) size else size * .45f; if (i == 0) moveTo(x + d * cos(a), y + d * sin(a)) else lineTo(x + d * cos(a), y + d * sin(a)) }
        close()
    }, p)

    private fun bubble(c: Canvas, p: Paint, shout: String, ink: Int) {
        p.typeface = Typeface.create(Typeface.SANS_SERIF, 900, false); p.textSize = 100f
        // Two words or more may take two lines.
        val words = shout.split(" "); val cut = (1 until words.size).minByOrNull { kotlin.math.abs(words.take(it).joinToString(" ").length - words.drop(it).joinToString(" ").length) }
        val lines = if (cut == null || shout.length <= 6) listOf(shout) else listOf(words.take(cut).joinToString(" "), words.drop(cut).joinToString(" "))
        p.textSize = min(100f, 100f * 420 / lines.maxOf { p.measureText(it) })
        val line = p.textSize * 1.08f; val w = lines.maxOf { p.measureText(it) } + 96; val h = line * lines.size + 72
        val x = 52f; val y = (H - h) / 2 - 20
        val shape = Path().apply {
            addRoundRect(x, y, x + w, y + h, 56f, 56f, Path.Direction.CW)
            op(Path().apply { moveTo(x + w - 40, y + h * .45f); lineTo(x + w + 52, y + h * .72f); lineTo(x + w - 60, y + h * .8f); close() }, Path.Op.UNION)
        }
        p.color = Color.argb(60, 0, 0, 0); c.save(); c.translate(0f, 12f); c.drawPath(shape, p); c.restore()
        p.color = Color.WHITE; c.drawPath(shape, p)
        p.color = ColorUtils.blendARGB(ink, Color.BLACK, .35f)
        lines.forEachIndexed { i, t -> c.drawText(t, x + (w - p.measureText(t)) / 2, y + 36 + line * i + p.textSize * .88f, p) }
    }
}
