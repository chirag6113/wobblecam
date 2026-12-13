package com.wobblecam.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wobblecam.app.R
import com.wobblecam.app.Thumbs
import com.wobblecam.app.filterById
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class Guest(val id: String, val x: Dp, val y: Dp, val size: Dp, val tilt: Float)
/** Back row first. */
private val CROWD = listOf(
    Guest("bibbo", (-96).dp, (-66).dp, 150.dp, -10f), Guest("santa", 94.dp, (-70).dp, 158.dp, 9f), Guest("hana", 0.dp, (-112).dp, 150.dp, 0f),
    Guest("snowy", (-62).dp, 10.dp, 148.dp, -6f), Guest("babbar", 66.dp, 8.dp, 156.dp, 6f), Guest("bananacat", 0.dp, 2.dp, 178.dp, 0f),
)

/** The cast jumps up one after another while the app gets ready. */
@Composable fun SplashScreen(onDone: () -> Unit) {
    val rise = remember { CROWD.map { Animatable(0f) } }; val bar = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { for (i in 0 until 20) { if (CROWD.all { it.id in Thumbs.images }) break; delay(50) }; rise.forEach { a -> launch { a.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }; delay(90) } }
        bar.animateTo(1f, tween(1900, easing = LinearEasing)); onDone()
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF8B6BFF), Violet, Color(0xFF4B2BD6))))) {
        Box(Modifier.align(Alignment.Center).offset(y = (-70).dp).size(330.dp).clip(CircleShape).background(Color(0x24FFFFFF)))
        Box(Modifier.align(Alignment.Center).offset(y = (-70).dp).size(250.dp).clip(CircleShape).background(Color(0x30FFFFFF)))
        CROWD.forEachIndexed { i, g ->
            FilterArt(filterById(g.id), Modifier.align(Alignment.Center).offset(g.x, g.y - 50.dp).size(g.size).graphicsLayer { val k = rise[i].value; scaleX = k; scaleY = k; translationY = (1 - k) * 260f; rotationZ = g.tilt; transformOrigin = TransformOrigin(.5f, 1f) })
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("WobbleCam", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
            Text("Film with viral 3D characters", Modifier.padding(top = 4.dp, bottom = 30.dp), color = Color(0xE6FFFFFF), fontSize = 16.sp)
            Box(Modifier.size(190.dp, 8.dp).clip(CircleShape).background(Color(0x40FFFFFF))) { Box(Modifier.fillMaxHeight().fillMaxWidth(bar.value).clip(CircleShape).background(Sun)) }
        }
    }
}

private class Page(val picture: Int, val color: Color, val title: String, val text: String)
/** The pictures are made by tools/people.py. */
private val PAGES = listOf(
    Page(R.drawable.welcome_couple, Color(0xFFFFD9C2), "Bring it into your room", "Point your phone and a 3D character stands right there with you."),
    Page(R.drawable.welcome_friends, Color(0xFFB9A6FF), "Make reels with friends", "Pick a dance, add meme music and sounds, and film it together."),
    Page(R.drawable.welcome_family, Color(0xFF2F6B57), "Share the fun", "Surprise your family, then send the video to everyone."),
)

@Composable fun IntroScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { PAGES.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == PAGES.lastIndex
    Box(Modifier.fillMaxSize().background(Color.White)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 2) { i ->
            val p = PAGES[i]
            Column(Modifier.fillMaxSize().background(p.color)) {
                Image(painterResource(p.picture), null, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Crop)
                Column(Modifier.fillMaxWidth().background(Color.White).padding(28.dp, 28.dp, 28.dp, 0.dp).height(124.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(p.title, style = Title.copy(fontSize = 27.sp, lineHeight = 32.sp), textAlign = TextAlign.Center)
                    Text(p.text, Modifier.padding(top = 10.dp), color = Mist, fontSize = 16.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding().height(116.dp))
            }
        }
        if (!last) Text("Skip", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp, 10.dp).clip(CircleShape).background(Color(0x59000000)).clickable(role = Role.Button, onClick = onDone).padding(16.dp, 8.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp, 0.dp, 24.dp, 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Dots(PAGES.size, pager.currentPage, Modifier.padding(bottom = 18.dp))
            BigButton(if (last) "Start filming" else "Next", Modifier.fillMaxWidth()) { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
        }
    }
}
