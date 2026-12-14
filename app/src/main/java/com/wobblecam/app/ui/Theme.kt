package com.wobblecam.app.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.wobblecam.app.R

/*
 * The look: pages are plain white and the colour comes from whichever character is on them.
 * Ink is for words and buttons, Record only ever means "film", Sun is the app itself.
 */
val Ink = Color(0xFF20124D)
val Mist = Color(0xFF685F80)
val Fog = Color(0xFFF3F1F8)
val Sun = Color(0xFFFFC83A)
val Grape = Color(0xFF6A47FF)
val Record = Color(0xFFFF3B4E)
/** Red that stays readable as small words on white. */
val Danger = Color(0xFFC9203A)

/** The app's own lettering, made by tools/font.py. For names and titles; everything else uses the phone's font. */
val Wobble = FontFamily(Font(R.font.wobble))
fun display(size: Int, color: Color = Color.Unspecified) = TextStyle(color = color, fontFamily = Wobble, fontSize = size.sp, lineHeight = (size * 1.06f).sp)

/** Words on a character's colour: dark on the light ones, white on the dark ones. */
fun inkOn(c: Color) = if (c.luminance() > .24f) Ink else Color.White
/** The floor of the 3D stage. Same sum as in BackgroundProgram, so pages can carry on where the stage ends. */
fun floorOf(c: Color) = Color(c.red * .9f, c.green * .9f, c.blue * .9f)

@Composable fun WobbleTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(
        primary = Ink, onPrimary = Color.White, secondary = Sun, background = Color.White, surface = Color.White, surfaceContainerLow = Color.White,
        surfaceContainerHigh = Color.White, onSurface = Ink, onBackground = Ink, onSurfaceVariant = Mist, secondaryContainer = Fog, surfaceContainerHighest = Fog, outline = Mist,
    ),
) { CompositionLocalProvider(LocalContentColor provides Ink, LocalTextStyle provides LocalTextStyle.current.copy(letterSpacing = 0.sp), content = content) }

/** Size of the window, not the phone: it also changes on foldables, tablets and in split screen. */
class Win(val width: Dp, val height: Dp) {
    /** Room for two things side by side. */
    val wide = width >= 840.dp || width >= 560.dp && width > height
    /** Hardly any height, so leave out what isn't needed. */
    val short = height < 600.dp
}
val LocalWin = staticCompositionLocalOf { Win(360.dp, 760.dp) }

/** Dark or light clock and battery at the top of the phone, for a page with this [ink]. Pages that say nothing get dark ones. */
@Composable fun StatusInk(ink: Color) {
    val window = LocalActivity.current?.window ?: return
    LaunchedEffect(ink) { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = ink != Color.White }
}

/** For tight places such as the tab bar: follows the phone's text size, but only so far. */
@Composable fun CalmText(most: Float = 1.2f, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, most)), content = content)
}

/** Anything that can be pressed squashes like jelly and springs back. */
fun Modifier.press(shape: Shape, color: Color, enabled: Boolean = true, label: String? = null, role: Role = Role.Button, onClick: () -> Unit) = composed {
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) 1f else 0f, if (down) spring(.8f, 1400f) else spring(.28f, 420f), label = "press")
    graphicsLayer { scaleX = 1 + k * .035f; scaleY = 1 - k * .07f }.clip(shape).background(color).clickable(touch, LocalIndication.current, enabled, label, role, onClick)
}
