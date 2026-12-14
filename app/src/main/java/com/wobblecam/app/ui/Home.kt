package com.wobblecam.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.wobblecam.app.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** The stage fills the top of the page, or the left side of a wide window. Everything else follows it. */
@Composable fun HomeScreen(store: Store, go: (Screen) -> Unit) {
    val win = LocalWin.current; val space = tabSpace()
    if (win.wide) Row(Modifier.fillMaxSize().background(Color.White)) {
        Stage(Modifier.weight(.46f).fillMaxHeight(), PaddingValues(start = space.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr) - 8.dp, bottom = space.calculateBottomPadding()), { false }, go)
        Column(Modifier.weight(.54f).fillMaxHeight().verticalScroll(rememberScrollState()).statusBarsPadding().padding(top = 20.dp, bottom = space.calculateBottomPadding() + 20.dp)) { Shelves(store, win.width * .54f, go) }
    } else Box(Modifier.fillMaxSize().background(Color.White)) {
        val stage = (win.height * .66f).coerceIn(340.dp, 760.dp); val scroll = rememberScrollState(); val px = with(LocalDensity.current) { (stage - 40.dp).toPx() }
        val past by remember(px) { derivedStateOf { scroll.value > px } }
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = space.calculateBottomPadding() + 12.dp)) {
            Stage(Modifier.fillMaxWidth().height(stage), PaddingValues(), { past }, go)
            Spacer(Modifier.height(22.dp))
            Shelves(store, win.width, go)
        }
        // Keeps the phone's clock readable once the stage has scrolled away.
        if (past) Box(Modifier.fillMaxWidth().background(Color.White.copy(alpha = .94f)).windowInsetsTopHeight(WindowInsets.statusBars))
    }
}

/** A live 3D character on a rug. The whole area takes its colour. */
@Composable private fun Stage(modifier: Modifier, space: PaddingValues, covered: () -> Boolean, go: (Screen) -> Unit) {
    val stars = remember { val winter = LocalDate.now().monthValue == 12; filtersIn(Category.VIRAL).let { v -> if (winter) v.sortedByDescending { it.id == "party" } else v }.take(6) }
    val engine = rememberEngine(); val pager = rememberPagerState { stars.size }; val star = stars[pager.currentPage]
    LaunchedEffect(pager.currentPage) {
        val e = star.effect as? Effect.Character ?: return@LaunchedEffect
        engine.stageClose = true; engine.stageColor = star.color; engine.setEffect(e); engine.play(e.moves.first(), toggle = false)
    }
    LaunchedEffect(Unit) { while (true) { delay(7000); if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % stars.size) } }
    val color = Color(star.color); val ink = inkOn(color)
    val win = LocalWin.current; val left = space.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr); val width = if (win.wide) win.width * .46f else win.width
    // Beside a white page the phone's icons have to be dark, whatever the stage looks like.
    StatusInk(if (win.wide || covered()) Ink else ink)
    SideEffect { engine.stageShift = left / width }
    Box(modifier.clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)).background(floorOf(color))) {
        Column(Modifier.fillMaxSize()) {
            EngineView(engine, Modifier.weight(1f).fillMaxWidth())
            Column(Modifier.fillMaxWidth().padding(space).padding(22.dp, 0.dp, 22.dp, 24.dp)) {
                BasicText(star.name, style = display(42, ink).copy(lineHeight = 1.1.em), maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(22.sp, if (win.short) 34.sp else 42.sp, 1.sp))
                Row(Modifier.padding(top = 12.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    FilmButton("Film together") { go(Screen.Record(star.id)) }
                    if (width - left >= 350.dp) Steps(stars.size, pager.currentPage, ink)
                }
            }
        }
        // Swipes anywhere above the name change the character.
        HorizontalPager(pager, Modifier.fillMaxWidth().fillMaxHeight(.68f)) { i -> Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { go(Screen.Record(stars[i].id)) }) }
        Row(Modifier.fillMaxWidth().padding(start = space.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)).statusBarsPadding().padding(22.dp, 10.dp, 14.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("WobbleCam", Modifier.weight(1f), style = display(25, ink), maxLines = 1)
            RoundButton(Icons.Rounded.Settings, "Settings", color = ink.copy(alpha = .12f), ink = ink) { go(Screen.Settings) }
        }
    }
}

@Composable private fun Steps(count: Int, at: Int, ink: Color) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    repeat(count) { i -> val c by animateColorAsState(ink.copy(alpha = if (i == at) 1f else .28f), label = "step"); Box(Modifier.size(8.dp).clip(CircleShape).background(c)) }
}

@Composable private fun Shelves(store: Store, width: Dp, go: (Screen) -> Unit) {
    val tile = if (width >= 560.dp) 156.dp else 128.dp
    ShelfTitle("Popular", "See all") { go(Screen.Choose(Category.VIRAL)) }
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(filtersIn(Category.VIRAL).take(14), key = { it.id }) { f -> PopTile(f, Modifier.width(tile)) { go(Screen.Record(f.id)) } }
    }
    val videos = remember { store.videos().take(8) }
    if (videos.isNotEmpty()) {
        ShelfTitle("Your videos", "See all") { go(Screen.Collection) }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(videos, key = { it.name }) { f -> VideoTile(f, store, Modifier.width(tile * .82f)) { go(Screen.Watch(f)) } } }
    }
    ShelfTitle("Who do you want to film?")
    val columns = if (width >= 560.dp) 4 else 2
    Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp)) {
        for (row in GROUPS.sortedByDescending { it.first == Category.FESTIVE && LocalDate.now().monthValue == 12 }.chunked(columns)) Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
            for ((c, face) in row) GroupTile(c, filterById(face), Modifier.weight(1f)) { go(Screen.Choose(c)) }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Each group and the character that stands for it. */
private val GROUPS = listOf(
    Category.CATS to "kaju", Category.ANIME to "hana", Category.FACE to "bugeyes", Category.PALS to "foxy",
    Category.FESTIVE to "santa", Category.RIDES to "volt", Category.MONSTERS to "fuzzle", Category.SPOOKY to "boo",
)

@Composable private fun ShelfTitle(text: String, more: String? = null, onMore: () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 6.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = display(24))
        if (more != null) Text(more, Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onMore).padding(12.dp, 12.dp), color = Grape, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }

@Composable private fun GroupTile(c: Category, face: Filter, modifier: Modifier, onClick: () -> Unit) {
    val color = Color(face.color)
    Column(modifier.press(RoundedCornerShape(26.dp), color, onClick = onClick).clipToBounds()) {
        CalmText(1.35f) { Text(c.label, Modifier.padding(16.dp, 14.dp, 8.dp, 0.dp), style = display(20, inkOn(color)), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        FilterArt(face, Modifier.align(Alignment.End).size(112.dp).offset(x = 4.dp, y = if (face.effect is Effect.Face) (-2).dp else 8.dp).padding(if (face.effect is Effect.Face) 12.dp else 0.dp))
    }
}

@Composable fun VideoTile(file: java.io.File, store: Store, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val poster by produceState<ImageBitmap?>(null, file) { value = withContext(Dispatchers.IO) { store.poster(file)?.asImageBitmap() } }
    Box(modifier.aspectRatio(.68f).press(RoundedCornerShape(20.dp), Fog, label = if (file.isPhoto) "Open photo" else "Play video", onClick = onClick)) {
        poster?.let { Image(it, if (file.isPhoto) "Photo" else "Video", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (!file.isPhoto) RecordDot(24.dp, Color.White, Modifier.align(Alignment.BottomStart).padding(0.dp).offset(10.dp, (-10).dp))
    }
}
