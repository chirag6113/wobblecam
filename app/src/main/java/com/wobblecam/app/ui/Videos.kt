package com.wobblecam.app.ui

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.wobblecam.app.Screen
import com.wobblecam.app.Store
import com.wobblecam.app.filterById
import com.wobblecam.app.isPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable private fun Player(file: File, modifier: Modifier = Modifier, ink: Color = Ink) {
    var view by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(true) }
    var at by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    // Filmed with the phone on its side, the video is wide.
    var shape by remember { mutableFloatStateOf(9f / 16f) }
    LaunchedEffect(view) {
        while (true) {
            view?.let { if (!dragging && it.duration > 0) at = it.currentPosition / it.duration.toFloat() }
            delay(100)
        }
    }
    Column(modifier, if (shape > 1f) Arrangement.Center else Arrangement.Top, Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f, false).padding(horizontal = 16.dp).aspectRatio(shape, matchHeightConstraintsFirst = shape < 1f).clip(RoundedCornerShape(28.dp)).background(Color.Black)) {
            AndroidView(
                { ctx -> VideoView(ctx).apply { setOnPreparedListener { p -> p.isLooping = true; if (p.videoWidth > 0 && p.videoHeight > 0) shape = p.videoWidth.toFloat() / p.videoHeight; start() }; setVideoPath(file.path); view = this } },
                Modifier.fillMaxSize(), onRelease = { it.stopPlayback() },
            )
        }
        Row(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", color = ink.copy(alpha = .1f), ink = ink) { view?.let { if (playing) it.pause() else it.start(); playing = !playing } }
            Spacer(Modifier.width(12.dp))
            Slider(at, { dragging = true; at = it }, Modifier.weight(1f), onValueChangeFinished = { view?.let { it.seekTo((at * it.duration).toInt()) }; dragging = false },
                colors = SliderDefaults.colors(thumbColor = ink, activeTrackColor = ink, inactiveTrackColor = ink.copy(alpha = .16f)))
        }
    }
}

/** A video or photo with what you can do with it: below it, or beside it in a wide window. */
@Composable private fun MediaPage(color: Color, top: @Composable () -> Unit, actions: @Composable ColumnScope.() -> Unit, media: @Composable (Modifier) -> Unit) {
    val frame = Modifier.fillMaxSize().background(color).safeDrawingPadding()
    if (LocalWin.current.wide) Row(frame) {
        media(Modifier.weight(1f).fillMaxHeight().padding(vertical = 12.dp))
        Column(Modifier.width(360.dp).fillMaxHeight().padding(end = 12.dp)) { top(); Spacer(Modifier.weight(1f)); Column(Modifier.padding(8.dp, 0.dp, 8.dp, 20.dp), Arrangement.spacedBy(10.dp), content = actions) }
    } else Column(frame, horizontalAlignment = Alignment.CenterHorizontally) {
        top(); media(Modifier.weight(1f).fillMaxWidth())
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(20.dp, 4.dp, 20.dp, 14.dp), Arrangement.spacedBy(10.dp), content = actions)
    }
}

@Composable fun ReviewScreen(take: File, store: Store, onBack: () -> Unit, onSaved: (File, Boolean) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val leave = { if (!saving) confirm = true }
    BackHandler(onBack = leave)
    MediaPage(Color.White, { TopBar("How does it look?", leave) }, {
        if (error) Text("Couldn't save the video. Free up some storage and try again.", color = Danger, fontSize = 15.sp)
        BigButton(if (saving) "Saving…" else "Save video", Modifier.fillMaxWidth(), icon = Icons.Rounded.Download, enabled = !saving) {
            saving = true; error = false
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { store.save(take) } }
                    .onSuccess { onSaved(it.first, it.second) }.onFailure { error = true; saving = false }
            }
        }
    }) { Player(take, it) }
    if (confirm) Confirm("Discard this video?", "You haven't saved it yet, so it can't be recovered.", "Discard", "Keep", { take.delete(); onBack() }) { confirm = false }
}

/** The character from the video gets the last word. */
@Composable fun DoneScreen(s: Screen.Done, store: Store, onHome: () -> Unit, onAgain: (String) -> Unit) {
    BackHandler(onBack = onHome)
    val star = filterById(s.filterId); val color = Color(star.color); val ink = inkOn(color)
    StatusInk(ink)
    MediaPage(color, {
        Row(Modifier.fillMaxWidth().padding(20.dp, 10.dp, 14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Saved!", style = display(40, ink))
                Text(if (s.inGallery) "It's in your gallery and in My videos" else "It's in My videos. Adding it to the gallery failed.", Modifier.padding(top = 2.dp), color = ink, fontSize = 15.sp)
            }
            FilterArt(star, Modifier.size(76.dp)); Spacer(Modifier.width(6.dp))
            RoundButton(Icons.Rounded.Home, "Home", color = Color.White, onClick = onHome)
        }
    }, {
        BigButton("Share", Modifier.fillMaxWidth(), icon = Icons.Rounded.Share) { store.share(s.video) }
        BigButton("Film again", Modifier.fillMaxWidth(), Color.White, Ink) { onAgain(s.filterId) }
    }) { Player(s.video, it, ink) }
}

@Composable fun CollectionScreen(store: Store, onOpen: (File) -> Unit, onCreate: () -> Unit) {
    val videos = remember { store.videos() }
    val space = tabSpace()
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().padding(start = space.calculateLeftPadding(LayoutDirection.Ltr))) {
        TopBar("My videos")
        if (videos.isEmpty()) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp, 8.dp, 20.dp, space.calculateBottomPadding() + 20.dp)) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Color(filterById("bananacat").color)).padding(24.dp, 26.dp, 24.dp, 24.dp)) {
                Text("Nothing filmed yet", style = display(32))
                Text("Pick someone silly, press record and your first video lands here.", Modifier.padding(top = 8.dp), fontSize = 16.sp, lineHeight = 23.sp)
                FilterArt(filterById("bananacat"), Modifier.align(Alignment.CenterHorizontally).size(if (LocalWin.current.short) 112.dp else 230.dp))
                FilmButton("Start filming", onClick = onCreate)
            }
        } else LazyVerticalGrid(GridCells.Adaptive(if (LocalWin.current.width >= 600.dp) 156.dp else 104.dp), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, space.calculateBottomPadding() + 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(videos, key = { it.name }) { f -> VideoTile(f, store, Modifier.fillMaxWidth()) { onOpen(f) } }
        }
    }
}

@Composable fun WatchScreen(video: File, store: Store, onBack: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    MediaPage(Color.White, {
        TopBar(if (video.isPhoto) "Photo" else "Video", onBack) { RoundButton(Icons.Rounded.Delete, "Delete") { confirm = true } }
    }, { BigButton("Share", Modifier.fillMaxWidth(), icon = Icons.Rounded.Share) { store.share(video) } }) { m ->
        if (video.isPhoto) {
            val photo by produceState<ImageBitmap?>(null, video) { value = withContext(Dispatchers.IO) { store.poster(video, full = true)?.asImageBitmap() } }
            Box(m.padding(16.dp, 0.dp, 16.dp, 14.dp), Alignment.Center) { photo?.let { Image(it, "Your photo", Modifier.clip(RoundedCornerShape(28.dp))) } }
        } else Player(video, m)
    }
    if (confirm) Confirm(if (video.isPhoto) "Delete this photo?" else "Delete this video?", "It will be removed from My videos. The copy in your gallery stays.", "Delete", "Cancel", { video.delete(); onBack() }) { confirm = false }
}
