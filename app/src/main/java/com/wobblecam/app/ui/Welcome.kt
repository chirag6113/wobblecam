package com.wobblecam.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wobblecam.app.R
import com.wobblecam.app.Thumbs
import com.wobblecam.app.filterById
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Three friends look over the bottom edge of the screen: id, place from left to right, size and tilt. */
private class Peek(val id: String, val x: Float, val size: Float, val tilt: Float)
private val PEEKS = listOf(Peek("babbar", -.31f, .6f, -9f), Peek("hana", .31f, .6f, 9f), Peek("bananacat", 0f, .72f, 0f))

/** The name lands letter by letter like jelly, then the cast looks in from below. */
@Composable fun SplashScreen(onDone: () -> Unit) {
    val letters = remember { List(9) { Animatable(0f) } }; val rise = remember { PEEKS.map { Animatable(0f) } }
    LaunchedEffect(Unit) {
        coroutineScope {
            letters.forEachIndexed { i, a -> launch { delay(i * 55L); a.animateTo(1f, spring(.38f, 260f)) } }
            launch {
                delay(420)
                for (i in 0 until 16) { if (PEEKS.all { it.id in Thumbs.images }) break; delay(50) }
                rise.forEach { a -> launch { a.animateTo(1f, spring(.55f, 220f)) }; delay(110) }
            }
            launch { delay(1750); onDone() }
        }
    }
    val win = LocalWin.current
    // Sized by the window, not by the text setting, so the name always fits.
    val size = minOf(win.width * .255f, win.height * .2f, 190.dp); val px = with(LocalDensity.current) { size.toSp() }
    Box(Modifier.fillMaxSize().background(Sun)) {
        Column(Modifier.align(Alignment.TopCenter).padding(top = win.height * .16f).clearAndSetSemantics { contentDescription = "WobbleCam" }, horizontalAlignment = Alignment.CenterHorizontally) {
            for ((from, line) in listOf(0 to "Wobble", 6 to "Cam")) Row {
                line.forEachIndexed { i, ch ->
                    val a = letters[from + i]
                    Text("$ch", Modifier.graphicsLayer {
                        val k = a.value; transformOrigin = TransformOrigin(.5f, 1f)
                        alpha = (k * 3).coerceIn(0f, 1f); translationY = (1 - k) * -size.toPx() * .9f; scaleY = .55f + .45f * k; scaleX = 1.3f - .3f * k
                    }, style = display(10).copy(fontSize = px, lineHeight = px * .92f), softWrap = false)
                }
            }
        }
        val base = minOf(win.width, win.height * .62f, 620.dp)
        PEEKS.forEachIndexed { i, p ->
            FilterArt(filterById(p.id), Modifier.align(Alignment.BottomCenter).offset(x = base * p.x).requiredSize(base * p.size).graphicsLayer { translationY = this.size.height * (1.1f - .92f * rise[i].value); rotationZ = p.tilt })
        }
    }
}

private class Page(val picture: Int, val color: Color, val title: String, val text: String)
/** The pictures are made by tools/people.py. */
private val PAGES = listOf(
    Page(R.drawable.welcome_couple, Color(0xFFFFCFA8), "Bring it into your room", "Point your phone at the floor and a 3D character stands there with you."),
    Page(R.drawable.welcome_friends, Color(0xFFB9A6FF), "Make reels with friends", "Pick a dance, add meme music and sounds, and film it together."),
    Page(R.drawable.welcome_family, Color(0xFF2F6B57), "Surprise the whole family", "Then send the video to everyone and watch them laugh."),
)

@Composable fun IntroScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { PAGES.size }; val scope = rememberCoroutineScope()
    val at = pager.currentPage; val win = LocalWin.current
    StatusInk(if (at == 2 && !win.wide) Color.White else Ink)
    BackHandler(at > 0) { scope.launch { pager.animateScrollToPage(at - 1) } }
    val next: () -> Unit = { if (at == PAGES.lastIndex) onDone() else scope.launch { pager.animateScrollToPage(at + 1) } }
    if (win.wide) Row(Modifier.fillMaxSize().background(Color.White)) {
        Pictures(pager, Modifier.weight(.52f).fillMaxHeight().clip(RoundedCornerShape(topEnd = 40.dp, bottomEnd = 40.dp)))
        Column(Modifier.weight(.48f).fillMaxHeight().safeDrawingPadding().padding(40.dp, 24.dp), Arrangement.Center) {
            Column(Modifier.widthIn(max = 460.dp).weight(1f, false).verticalScroll(rememberScrollState())) {
                Story(at, Ink, Modifier.fillMaxWidth()); Spacer(Modifier.height(28.dp)); Words(at, if (win.short) 36 else 48)
            }
            Spacer(Modifier.height(24.dp)); Buttons(at, next, onDone, Modifier.widthIn(max = 460.dp))
        }
    } else Column(Modifier.fillMaxSize().background(Color.White)) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp))) {
            Pictures(pager, Modifier.fillMaxSize())
            Story(at, if (at == 2) Color.White else Ink, Modifier.statusBarsPadding().padding(20.dp, 14.dp).fillMaxWidth())
        }
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp).fillMaxWidth().navigationBarsPadding().padding(24.dp, if (win.short) 16.dp else 26.dp, 24.dp, 16.dp)) {
            Words(at, if (win.short) 27 else 36); Spacer(Modifier.height(if (win.short) 12.dp else 22.dp)); Buttons(at, next, onDone)
        }
    }
}

@Composable private fun Pictures(pager: PagerState, modifier: Modifier) = HorizontalPager(pager, modifier, beyondViewportPageCount = 2) { i ->
    Image(painterResource(PAGES[i].picture), null, Modifier.fillMaxSize().background(PAGES[i].color), contentScale = ContentScale.Crop)
}

/** Progress like the bars on top of a story, as that is what people are here to make. */
@Composable private fun Story(at: Int, color: Color, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(6.dp)) {
    repeat(PAGES.size) { i ->
        val k by animateFloatAsState(if (i <= at) 1f else 0f, tween(350), label = "story")
        Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(color.copy(alpha = .25f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(k).clip(CircleShape).background(color)) }
    }
}

@Composable private fun Words(at: Int, size: Int) = AnimatedContent(at, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(120)) }, label = "words") { i ->
    Column(Modifier.fillMaxWidth()) {
        Text(PAGES[i].title, style = display(size), minLines = if (LocalWin.current.width < 560.dp) 2 else 1)
        Text(PAGES[i].text, Modifier.padding(top = 10.dp), color = Mist, fontSize = 17.sp, lineHeight = 24.sp, minLines = 2)
    }
}

@Composable private fun Buttons(at: Int, next: () -> Unit, skip: () -> Unit, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    if (at < PAGES.lastIndex) {
        Box(Modifier.press(CircleShape, Color.White, onClick = skip).heightIn(min = 58.dp).padding(horizontal = 18.dp), Alignment.Center) { Text("Skip", color = Mist, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.weight(1f)); BigButton("Next", Modifier.widthIn(min = 150.dp), onClick = next)
    } else FilmButton("Start filming", Modifier.fillMaxWidth(), onClick = next)
}
