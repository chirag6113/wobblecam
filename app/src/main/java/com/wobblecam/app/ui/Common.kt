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
import androidx.compose.ui.graphics.Brush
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

val Paper = Color(0xFFF6F5FB)
val Ink = Color(0xFF1F1B33)
val Mist = Color(0xFF716C86)
val Violet = Color(0xFF6A47FF)
val Lilac = Color(0xFFEAE5FF)
val Sun = Color(0xFFFFC83A)
val Coral = Color(0xFFF0475A)
val Title = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = (-.5).sp)

@Composable fun WobbleTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(
        primary = Violet, onPrimary = Color.White, secondary = Sun, background = Paper, surface = Color.White, surfaceContainerLow = Paper,
        surfaceContainerHigh = Color.White, onSurface = Ink, onBackground = Ink, onSurfaceVariant = Mist, secondaryContainer = Lilac,
    ),
) { CompositionLocalProvider(LocalContentColor provides Ink, content = content) }

@Composable fun BigButton(
    text: String, modifier: Modifier = Modifier, color: Color = Violet, ink: Color = Color.White,
    icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit,
) = Button(onClick, modifier.heightIn(min = 54.dp), enabled, RoundedCornerShape(18.dp), ButtonDefaults.buttonColors(color, ink)) {
    if (icon != null) { Icon(icon, null); Spacer(Modifier.width(8.dp)) }
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
}

/** Dark glass over the camera, or white on a light page. */
@Composable fun RoundButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, light: Boolean = false, onClick: () -> Unit) =
    Box(modifier.size(46.dp).clip(CircleShape).background(if (light) Color.White else Color(0x73000000)).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icon, label, tint = if (light) Ink else Color.White)
    }

@Composable fun Dots(count: Int, at: Int, modifier: Modifier = Modifier, color: Color = Violet) = Row(modifier, Arrangement.spacedBy(6.dp)) {
    repeat(count) { Box(Modifier.size(if (it == at) 22.dp else 7.dp, 7.dp).clip(CircleShape).background(color.copy(alpha = if (it == at) 1f else .4f))) }
}

@Composable fun TopBar(title: String, onBack: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", light = true, onClick = onBack)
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

/** Rays and a glow behind a character, in the filter's own colour. */
@Composable fun Burst(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.background(color)) {
    val c = Offset(size.width / 2, size.height * .5f); val r = size.maxDimension
    for (i in 0 until 12) {
        val a = i * Math.PI.toFloat() / 6; val b = a + Math.PI.toFloat() / 12
        drawPath(Path().apply { moveTo(c.x, c.y); lineTo(c.x + cos(a) * r, c.y + sin(a) * r); lineTo(c.x + cos(b) * r, c.y + sin(b) * r); close() }, Color.White.copy(alpha = .13f))
    }
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .5f), Color.Transparent), c, size.minDimension * .62f), size.minDimension * .62f, c)
}

@Composable fun FilterCard(filter: Filter, modifier: Modifier = Modifier, small: Boolean = false, onClick: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(if (small) 20.dp else 26.dp)).background(Color.White).clickable(role = Role.Button, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Burst(Color(filter.color), Modifier.fillMaxSize())
            FilterArt(filter, Modifier.align(Alignment.Center).fillMaxSize(if (filter.effect is Effect.Face) .8f else 1f))
            if (filter.hot && !small) Text("HOT", Modifier.padding(10.dp).clip(CircleShape).background(Color.White).padding(10.dp, 4.dp), color = Coral, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
        Text(filter.name, Modifier.fillMaxWidth().padding(6.dp, if (small) 9.dp else 13.dp), fontWeight = FontWeight.ExtraBold, fontSize = if (small) 13.sp else 16.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
