package com.wobblecam.app.ui

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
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

val Ink = Color(0xFF17123A)
val InkSoft = Color(0xFF261F57)
val Lime = Color(0xFFC6F432)
val Coral = Color(0xFFFF6B5E)
val Sky = Color(0xFF5CC8FF)
val Grape = Color(0xFFB58CFF)
val Mist = Color(0xFFC9C3EC)
val Title = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = (-.5).sp)

@Composable fun WobbleTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Lime, onPrimary = Ink, secondary = Coral, background = Ink, surface = InkSoft, surfaceContainerLow = InkSoft,
        surfaceContainerHigh = InkSoft, onSurface = Color.White, onBackground = Color.White, onSurfaceVariant = Mist,
    ),
) { CompositionLocalProvider(LocalContentColor provides Color.White, content = content) }

@Composable fun BigButton(
    text: String, modifier: Modifier = Modifier, color: Color = Lime, ink: Color = Ink,
    icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit,
) = Button(onClick, modifier.heightIn(min = 56.dp), enabled, RoundedCornerShape(20.dp), ButtonDefaults.buttonColors(color, ink)) {
    if (icon != null) { Icon(icon, null); Spacer(Modifier.width(8.dp)) }
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
}

@Composable fun RoundButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, active: Boolean = false, size: Dp = 48.dp, onClick: () -> Unit) =
    Box(modifier.size(size).clip(CircleShape).background(if (active) Lime else Color(0x99110C2E)).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icon, label, tint = if (active) Ink else Color.White)
    }

@Composable fun TopBar(title: String, onBack: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
        Spacer(Modifier.width(14.dp))
        Text(title, style = Title)
    }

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
        oval(0f, .22f, .24f, .155f, Color(0xFF7A1E35)); oval(0f, .3f, .15f, .07f, Coral); oval(0f, .115f, .17f, .035f, Color.White)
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

@Composable fun FilterCard(filter: Filter, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.clip(RoundedCornerShape(28.dp)).background(Color(filter.color)).clickable(role = Role.Button, onClick = onClick)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FilterArt(filter, Modifier.fillMaxWidth().aspectRatio(1.08f).padding(10.dp))
            Text(
                filter.name, Modifier.fillMaxWidth().background(Ink.copy(alpha = .9f)).padding(12.dp, 11.dp),
                fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (filter.hot) Text("HOT", Modifier.padding(12.dp).clip(CircleShape).background(Ink).padding(10.dp, 4.dp), color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Black)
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
