package com.wobblecam.app.ui

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextAlign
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

@Composable private fun Player(file: File, modifier: Modifier = Modifier) {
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
        Box(Modifier.weight(1f, false).padding(horizontal = if (shape > 1f) 16.dp else 0.dp).aspectRatio(shape, matchHeightConstraintsFirst = shape < 1f).clip(RoundedCornerShape(24.dp)).background(Color.Black)) {
            AndroidView(
                { ctx -> VideoView(ctx).apply { setOnPreparedListener { p -> p.isLooping = true; if (p.videoWidth > 0 && p.videoHeight > 0) shape = p.videoWidth.toFloat() / p.videoHeight; start() }; setVideoPath(file.path); view = this } },
                Modifier.fillMaxSize(), onRelease = { it.stopPlayback() },
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ view?.let { if (playing) it.pause() else it.start(); playing = !playing } }) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play")
            }
            Slider(at, { dragging = true; at = it }, Modifier.weight(1f), onValueChangeFinished = { view?.let { it.seekTo((at * it.duration).toInt()) }; dragging = false })
        }
    }
}

@Composable private fun Confirm(title: String, text: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(
    onDismissRequest = onNo, confirmButton = { TextButton(onYes) { Text(yes, color = Coral) } }, dismissButton = { TextButton(onNo) { Text(no) } },
    title = { Text(title) }, text = { Text(text) },
)

@Composable fun ReviewScreen(take: File, store: Store, onBack: () -> Unit, onSaved: (File, Boolean) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    BackHandler { if (!saving) confirm = true }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar("How does it look?") { if (!saving) confirm = true }
        Player(take, Modifier.weight(1f))
        if (error) Text("Couldn't save the video. Free up some storage and try again.", Modifier.padding(16.dp, 4.dp), color = Coral)
        BigButton(if (saving) "Saving…" else "Save video", Modifier.fillMaxWidth().padding(horizontal = 20.dp), icon = Icons.Rounded.Download, enabled = !saving) {
            saving = true; error = false
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { store.save(take) } }
                    .onSuccess { onSaved(it.first, it.second) }.onFailure { error = true; saving = false }
            }
        }
    }
    if (confirm) Confirm("Discard this video?", "You haven't saved it yet, so it can't be recovered.", "Discard", "Keep", { take.delete(); onBack() }) { confirm = false }
}

@Composable fun DoneScreen(s: Screen.Done, store: Store, onHome: () -> Unit, onAgain: (String) -> Unit) {
    BackHandler(onBack = onHome)
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(20.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Saved!", style = Title.copy(fontSize = 32.sp))
                Text(if (s.inGallery) "It's in your gallery and My videos" else "It's in My videos. Adding it to the gallery failed.", color = Mist)
            }
            RoundButton(Icons.Rounded.Home, "Home", light = true, onClick = onHome)
        }
        Player(s.video, Modifier.weight(1f))
        Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp)) {
            BigButton("Film again", Modifier.weight(1f), Lilac, Violet) { onAgain(s.filterId) }
            BigButton("Share", Modifier.weight(1f), icon = Icons.Rounded.Share) { store.share(s.video) }
        }
    }
}

@Composable fun CollectionScreen(store: Store, onBack: () -> Unit, onOpen: (File) -> Unit, onCreate: () -> Unit) {
    val videos = remember { store.videos() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar("My videos", onBack)
        if (videos.isEmpty()) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            FilterArt(filterById("bananacat"), Modifier.size(190.dp))
            Text("Nothing here yet", style = Title)
            Text("Film something silly and it will show up here.", Modifier.padding(top = 6.dp, bottom = 22.dp), color = Mist, textAlign = TextAlign.Center)
            BigButton("Pick a filter", onClick = onCreate)
        } else LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 40.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(videos, key = { it.name }) { f ->
                val poster by produceState<ImageBitmap?>(null, f) { value = withContext(Dispatchers.IO) { store.poster(f)?.asImageBitmap() } }
                Box(Modifier.aspectRatio(9f / 14f).clip(RoundedCornerShape(22.dp)).background(Lilac).clickable { onOpen(f) }, Alignment.Center) {
                    poster?.let { Image(it, if (f.isPhoto) "Open photo" else null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    if (!f.isPhoto) Icon(Icons.Rounded.PlayCircle, "Play video", Modifier.size(46.dp), tint = Color.White)
                }
            }
        }
    }
}

@Composable fun WatchScreen(video: File, store: Store, onBack: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), Arrangement.SpaceBetween) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", light = true, onClick = onBack)
            RoundButton(Icons.Rounded.Delete, "Delete", light = true) { confirm = true }
        }
        if (video.isPhoto) {
            val photo by produceState<ImageBitmap?>(null, video) { value = withContext(Dispatchers.IO) { store.poster(video, full = true)?.asImageBitmap() } }
            Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 14.dp), Alignment.Center) { photo?.let { Image(it, "Your photo", Modifier.clip(RoundedCornerShape(24.dp))) } }
        } else Player(video, Modifier.weight(1f).fillMaxWidth())
        BigButton("Share", Modifier.fillMaxWidth().padding(horizontal = 20.dp), icon = Icons.Rounded.Share) { store.share(video) }
    }
    if (confirm) Confirm(if (video.isPhoto) "Delete this photo?" else "Delete this video?", "It will be removed from My videos. The copy in your gallery stays.", "Delete", "Cancel", { video.delete(); onBack() }) { confirm = false }
}
