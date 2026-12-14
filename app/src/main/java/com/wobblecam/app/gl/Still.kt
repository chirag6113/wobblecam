package com.wobblecam.app.gl

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.camera.core.ImageProxy

/** A photo straight from the camera, waiting to get its character. [matrix] leads from the upright picture to the pixels, [pose] is how the phone was held. */
class Still(val picture: Bitmap, val matrix: FloatArray, val aspect: Float, val pose: FloatArray?) {
    companion object {
        fun from(image: ImageProxy, mirrored: Boolean, pose: FloatArray?): Still {
            val buffer = image.planes[0].buffer; val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
            val picture = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("No picture")
            val turn = image.imageInfo.rotationDegrees
            val aspect = if (turn % 180 == 0) picture.width.toFloat() / picture.height else picture.height.toFloat() / picture.width
            return Still(picture, matrix(turn, mirrored), aspect, pose)
        }

        /**
         * From a point in the upright picture (0..1, y up) to the same point in the camera's own picture (0..1, y down),
         * which has to be turned clockwise by [turn] degrees to be upright. Selfies are [mirrored], like the live picture.
         */
        fun matrix(turn: Int, mirrored: Boolean): FloatArray {
            // x and y down of the upright picture as a * u + b * v + c.
            val x = if (mirrored) floatArrayOf(-1f, 0f, 1f) else floatArrayOf(1f, 0f, 0f); val y = floatArrayOf(0f, -1f, 1f)
            fun flip(r: FloatArray) = floatArrayOf(-r[0], -r[1], 1 - r[2])
            val (px, py) = when ((turn % 360 + 360) % 360) { 90 -> y to flip(x); 180 -> flip(x) to flip(y); 270 -> flip(y) to x; else -> x to y }
            return floatArrayOf(px[0], py[0], 0f, 0f, px[1], py[1], 0f, 0f, 0f, 0f, 1f, 0f, px[2], py[2], 0f, 1f)
        }
    }
}
