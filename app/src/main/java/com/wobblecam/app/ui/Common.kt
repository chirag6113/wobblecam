package com.wobblecam.app.ui

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.wobblecam.app.Effect
import com.wobblecam.app.Filter
import com.wobblecam.app.Thumbs
import com.wobblecam.app.gl.GlEngine
import kotlin.math.cos
import kotlin.math.sin

/** The main thing to do on a page. */
@Composable fun BigButton(text: String, modifier: Modifier = Modifier, color: Color = Ink, ink: Color = Color.White, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) =
    Row(modifier.press(CircleShape, if (enabled) color else color.copy(alpha = .5f), enabled, onClick = onClick).heightIn(min = 58.dp).padding(24.dp, 10.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(22.dp), tint = ink); Spacer(Modifier.width(10.dp)) }
        Text(text, style = display(19, ink), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

/** Every way into the camera looks like its record button. */
@Composable fun FilmButton(text: String, modifier: Modifier = Modifier, color: Color = Ink, ink: Color = Color.White, onClick: () -> Unit) =
    Row(modifier.press(CircleShape, color, onClick = onClick).heightIn(min = 60.dp).padding(start = 9.dp, end = 24.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RecordDot(42.dp, ink); Spacer(Modifier.width(13.dp))
        Text(text, style = display(19, ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

@Composable fun RecordDot(size: Dp, ring: Color, modifier: Modifier = Modifier) =
    Box(modifier.size(size).border(size * .075f, ring, CircleShape).padding(size * .15f).clip(CircleShape).background(Record))

/** A round button: white or grey on a page, dark glass over the camera. */
@Composable fun RoundButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, color: Color = Fog, ink: Color = Ink, onClick: () -> Unit) =
    Box(modifier.press(CircleShape, color, onClick = onClick).size(48.dp), Alignment.Center) { Icon(icon, label, tint = ink) }

/** Title at the top of a page, with a way back unless the tabs take care of that. */
@Composable fun TopBar(title: String, onBack: (() -> Unit)? = null, modifier: Modifier = Modifier, end: @Composable () -> Unit = {}) =
    Row(modifier.fillMaxWidth().padding(start = if (onBack == null) 20.dp else 12.dp, end = 14.dp, top = 10.dp, bottom = 12.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) { RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack); Spacer(Modifier.width(14.dp)) }
        Text(title, Modifier.weight(1f), style = display(30), maxLines = 1, overflow = TextOverflow.Ellipsis)
        end()
    }

/** A yes-or-no question. */
@Composable fun Confirm(title: String, text: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(
    onDismissRequest = onNo, confirmButton = { TextButton(onYes) { Text(yes, color = Danger, fontWeight = FontWeight.Bold) } }, dismissButton = { TextButton(onNo) { Text(no, fontWeight = FontWeight.Bold) } },
    title = { Text(title, style = display(24)) }, text = { Text(text, color = Mist, fontSize = 16.sp) }, shape = RoundedCornerShape(28.dp), containerColor = Color.White,
)

@Composable fun FilterArt(filter: Filter, modifier: Modifier = Modifier) {
    when (val e = filter.effect) {
        is Effect.Character -> {
            val image = Thumbs.images[e.id]
            if (image != null) Image(image, filter.name, modifier) else Box(modifier)
        }
        is Effect.Face -> FaceArt(filter.id, modifier)
    }
}

/** A cartoon face bent the same way the filter bends a real one. */
@Composable private fun FaceArt(id: String, modifier: Modifier) = Canvas(modifier) {
    val u = size.minDimension
    val c = Offset(size.width / 2, size.height / 2)
    fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Color) =
        drawOval(color, Offset(c.x + (x - rx) * u, c.y + (y - ry) * u), Size(2 * rx * u, 2 * ry * u))

    val martian = id == "alienface"; val potato = id == "potato"; val bug = id == "bugeyes"
    val k = if (id == "tiny") .5f else 1f
    val skin = if (martian) Color(0xFF6CC84A) else Color(0xFFFFD2A6)
    if (martian) { oval(0f, -.08f, .4f, .32f, skin); oval(0f, .18f, .2f, .22f, skin) }
    else { oval(0f, -.06f, .36f, .37f, Color(0xFF3A2A4D)); oval(0f, .03f, .32f, .37f, skin) }

    val eye = if (bug) .145f else if (martian) .11f else .062f * k
    for (s in listOf(-1f, 1f)) {
        val x = s * (if (bug) .155f else .13f * k)
        oval(x, -.05f, eye, eye * 1.12f, Color.White)
        oval(x * .95f, -.04f, eye * .52f, eye * .58f, Ink)
    }
    val nose = if (potato) .13f else .032f * k
    oval(0f, .08f * k + .01f, nose, nose * .85f, if (potato) Color(0xFFFF9E80) else if (martian) Color(0xFF4C9A30) else Color(0xFFF2AE7C))
    if (id == "bigmouth") {
        oval(0f, .22f, .24f, .155f, Color(0xFF7A1E35)); oval(0f, .3f, .15f, .07f, Record); oval(0f, .115f, .17f, .035f, Color.White)
    } else oval(0f, if (potato) .28f else if (k < 1f) .13f else .22f, .085f * k, .035f * k, Color(0xFF7A1E35))
    if (id == "swirl") {
        val path = Path()
        for (i in 0..150) {
            val a = i * .12f; val r = i / 150f * .3f * u
            val x = c.x + cos(a) * r; val y = c.y + sin(a) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Color(0xCC6A3FD6), style = Stroke(u * .025f))
    }
}

/** A character standing on its own colour, with its head sticking out over the top. */
@Composable fun PopTile(filter: Filter, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(.94f), Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(.8f).press(RoundedCornerShape(24.dp), Color(filter.color), label = "Film with ${filter.name}", onClick = onClick))
            FilterArt(filter, if (filter.effect is Effect.Face) Modifier.fillMaxSize(.82f).padding(bottom = 6.dp) else Modifier.fillMaxSize())
        }
        Text(filter.name, Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp), fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

/** The GL output. The engine decides what is drawn in it. */
@Composable fun EngineView(engine: GlEngine, modifier: Modifier = Modifier) = AndroidView(
    factory = { ctx ->
        TextureView(ctx).apply {
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) = engine.attachPreview(s, w, h)
                override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = engine.attachPreview(s, w, h)
                override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { engine.detachPreview(); return true }
                override fun onSurfaceTextureUpdated(s: SurfaceTexture) = Unit
            }
        }
    },
    modifier = modifier,
)

@Composable fun rememberEngine(): GlEngine {
    val engine = remember { GlEngine() }
    DisposableEffect(Unit) { onDispose { engine.release() } }
    return engine
}
