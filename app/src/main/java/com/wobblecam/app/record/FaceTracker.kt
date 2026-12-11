package com.wobblecam.app.record

import android.graphics.PointF
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.wobblecam.app.Anchor
import com.wobblecam.app.gl.FacePoints

/** Finds the biggest face on-device (no network) and reports it in preview coordinates. */
class FaceTracker(private val mirrored: () -> Boolean, private val onFace: (FacePoints?) -> Unit) : ImageAnalysis.Analyzer {
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL).setMinFaceSize(.15f).build(),
    )

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(proxy: ImageProxy) {
        val image = proxy.image ?: return proxy.close()
        val degrees = proxy.imageInfo.rotationDegrees
        val turned = degrees % 180 != 0
        val w = (if (turned) proxy.height else proxy.width).toFloat(); val h = (if (turned) proxy.width else proxy.height).toFloat()
        detector.process(InputImage.fromMediaImage(image, degrees))
            .addOnSuccessListener { faces -> onFace(faces.maxByOrNull { it.boundingBox.width() }?.let { convert(it, w, h, mirrored()) }) }
            .addOnCompleteListener { proxy.close() }
    }

    fun close() { detector.close(); onFace(null) }

    private fun convert(face: Face, w: Float, h: Float, mirror: Boolean): FacePoints {
        fun at(type: Int) = face.getLandmark(type)?.position
        val box = face.boundingBox
        val left = at(FaceLandmark.LEFT_EYE) ?: PointF(box.left + box.width() * .68f, box.top + box.height() * .4f)
        val right = at(FaceLandmark.RIGHT_EYE) ?: PointF(box.left + box.width() * .32f, box.top + box.height() * .4f)
        val eyes = PointF((left.x + right.x) / 2, (left.y + right.y) / 2)
        val lip = at(FaceLandmark.MOUTH_BOTTOM) ?: PointF(box.exactCenterX(), box.top + box.height() * .82f)
        // Work along the face's own axis so effects hold when the head tilts.
        fun along(k: Float) = PointF(eyes.x + (lip.x - eyes.x) * k, eyes.y + (lip.y - eyes.y) * k)
        val points = mapOf(
            Anchor.LEFT_EYE to left, Anchor.RIGHT_EYE to right, Anchor.MOUTH to along(.88f), Anchor.NOSE to (at(FaceLandmark.NOSE_BASE) ?: along(.5f)),
            Anchor.CHIN to along(1.35f), Anchor.FOREHEAD to along(-.55f), Anchor.CENTER to along(.42f),
        )
        return FacePoints(points.mapValues { (_, p) -> toPreview(p.x / w, p.y / h, w / h, mirror) }, box.height() / h * maxOf(1f, PREVIEW_ASPECT / (w / h)))
    }

    companion object {
        const val PREVIEW_ASPECT = 9f / 16f

        /** Maps a 0..1 image point (y down) to the centre-cropped 9:16 preview (y up). */
        fun toPreview(x: Float, y: Float, imageAspect: Float, mirror: Boolean): Pair<Float, Float> {
            var px = x; var py = y
            if (imageAspect > PREVIEW_ASPECT) px = (x - .5f) * imageAspect / PREVIEW_ASPECT + .5f
            else py = (y - .5f) * PREVIEW_ASPECT / imageAspect + .5f
            return (if (mirror) 1f - px else px) to 1f - py
        }
    }
}
