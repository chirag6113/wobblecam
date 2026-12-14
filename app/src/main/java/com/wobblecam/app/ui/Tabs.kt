package com.wobblecam.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wobblecam.app.Category
import com.wobblecam.app.Screen

enum class Tab(val label: String, val icon: ImageVector, val screen: Screen) {
    HOME("Home", Icons.Rounded.Home, Screen.Home), FILTERS("Filters", Icons.Rounded.GridView, Screen.Choose(Category.ALL)),
    TRENDING("Trending", Icons.Rounded.Whatshot, Screen.Trending), VIDEOS("My videos", Icons.Rounded.VideoLibrary, Screen.Collection);

    companion object {
        fun of(s: Screen) = when (s) { Screen.Home -> HOME; is Screen.Choose -> FILTERS; Screen.Trending -> TRENDING; Screen.Collection -> VIDEOS; else -> null }
    }
}

/** What the tab bar covers: the bottom edge, or the left one when the window is wide. */
@Composable fun tabSpace(): PaddingValues {
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    return if (LocalWin.current.wide) PaddingValues(start = bars.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr) + 104.dp, bottom = bars.calculateBottomPadding())
    else PaddingValues(bottom = bars.calculateBottomPadding() + 92.dp)
}

/** Floats over the page, with the record button in the middle. Lies along the bottom, or stands on the left in a wide window. */
@Composable fun TabBar(current: Tab, onTab: (Tab) -> Unit, onFilm: () -> Unit, modifier: Modifier = Modifier) = CalmText {
    @Composable fun item(t: Tab, m: Modifier) {
        val on = t == current
        val ink by animateColorAsState(if (on) Sun else Color(0xC7FFFFFF), label = "tab")
        Column(m.clip(RoundedCornerShape(20.dp)).semantics { selected = on }.clickable(role = Role.Tab) { onTab(t) }.padding(vertical = 8.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Icon(t.icon, null, Modifier.size(25.dp), tint = ink)
            Text(t.label, color = ink, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    @Composable fun film() = Box(Modifier.press(CircleShape, Color.Transparent, onClick = onFilm).semantics { contentDescription = "Open camera" }.padding(4.dp)) { RecordDot(54.dp, Color.White) }
    if (LocalWin.current.wide) Column(modifier.padding(16.dp).clip(RoundedCornerShape(36.dp)).background(Ink).width(76.dp).padding(4.dp, 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        item(Tab.HOME, Modifier.fillMaxWidth()); item(Tab.FILTERS, Modifier.fillMaxWidth()); film(); item(Tab.TRENDING, Modifier.fillMaxWidth()); item(Tab.VIDEOS, Modifier.fillMaxWidth())
    } else Box(Modifier.fillMaxWidth().then(if (current == Tab.TRENDING) Modifier else Modifier.background(Brush.verticalGradient(0f to Color(0x00FFFFFF), .6f to Color(0xD9FFFFFF), 1f to Color.White))), Alignment.BottomCenter) { Row(modifier.padding(12.dp, 10.dp).widthIn(max = 440.dp).fillMaxWidth().clip(CircleShape).background(Ink).height(70.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        item(Tab.HOME, Modifier.weight(1f)); item(Tab.FILTERS, Modifier.weight(1f)); film(); item(Tab.TRENDING, Modifier.weight(1f)); item(Tab.VIDEOS, Modifier.weight(1f))
    } }
}
