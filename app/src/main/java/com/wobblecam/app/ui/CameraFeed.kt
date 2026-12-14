package com.wobblecam.app.ui

import android.util.Range
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wobblecam.app.gl.GlEngine
import com.wobblecam.app.record.FaceTracker
import java.util.concurrent.Executors

/** A running camera. [still] takes full-quality photos, when this phone can do that next to the live picture. */
class Feed(val camera: Camera, val still: ImageCapture?)

/**
 * The frames-a-second range to ask for, out of what the camera [offers]. It must be free to slow down in a dim room:
 * held at a fixed 30, some phones hardly raise their sensitivity either and the picture turns almost black.
 * The engine draws extra frames in between, so characters keep moving smoothly.
 */
fun calmest(offers: List<Pair<Int, Int>>): Pair<Int, Int>? = offers.filter { it.second == 30 }.let { l -> l.filter { it.first <= 15 }.maxByOrNull { it.first } ?: l.minByOrNull { it.first } }

@Composable fun CameraFeed(engine: GlEngine, front: Boolean, faces: Boolean, sharp: Boolean, turned: Int, onFeed: (Feed?) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    LaunchedEffect(front, faces, sharp, turned) {
        val provider = ProcessCameraProvider.awaitInstance(context)
        fun selector(w: Int, h: Int, rule: Int = ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER) = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY).setResolutionStrategy(ResolutionStrategy(Size(w, h), rule)).build()
        val want = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        if (!provider.hasCamera(want)) { onError("This phone doesn't have a ${if (front) "front" else "back"} camera."); return@LaunchedEffect }
        val speed = calmest(runCatching { provider.getCameraInfo(want).supportedFrameRateRanges }.getOrNull().orEmpty().map { it.lower to it.upper })
        val preview = Preview.Builder().setResolutionSelector(if (sharp) selector(1920, 1080) else selector(1280, 720)).apply { if (speed != null) setTargetFrameRate(Range(speed.first, speed.second)) }
            .build().apply { setSurfaceProvider(ContextCompat.getMainExecutor(context), engine::provideCamera) }
        val still = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setJpegQuality(97)
            .setResolutionSelector(selector(3840, 2160, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()
        val tracker = if (faces) FaceTracker({ front }) { engine.face = it } else null
        val base = ArrayList<UseCase>().apply { add(preview); if (tracker != null) add(ImageAnalysis.Builder().setResolutionSelector(selector(640, 360)).build().apply { setAnalyzer(executor, tracker) }) }
        try {
            provider.unbindAll()
            // Simple cameras can't give everything at once. Then photos are taken from the live picture instead.
            val feed = try { Feed(provider.bindToLifecycle(owner, want, *base.toTypedArray(), still), still) } catch (e: IllegalArgumentException) { provider.unbindAll(); Feed(provider.bindToLifecycle(owner, want, *base.toTypedArray()), null) }
            onFeed(feed)
            kotlinx.coroutines.awaitCancellation()
        } catch (e: IllegalArgumentException) { onError("The camera couldn't start. Close other camera apps and try again.") }
        finally { provider.unbind(*base.toTypedArray(), still); tracker?.close(); onFeed(null) }
    }
}
