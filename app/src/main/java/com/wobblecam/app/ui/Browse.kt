package com.wobblecam.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wobblecam.app.*
import com.wobblecam.app.gl.Anim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class Page(val id: String, val anim: Anim, val title: String, val text: String)
private val PAGES = listOf(
    Page("pup", Anim.WAVE, "Meet your new co-star", "Drop a 3D pal into your room and film together."),
    Page("noodle", Anim.DANCE, "You call the moves", "Make them dance, jump, spin and run with the joystick."),
    Page("alien", Anim.JUMP, "Get a little weird", "Bend your face, add a beat and share the video."),
)

@Composable fun IntroScreen(onDone: () -> Unit) {
    val engine = rememberEngine()
    val pager = rememberPagerState { PAGES.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.currentPage) {
        val p = PAGES[pager.currentPage]
        engine.stageColor = filterById(p.id).color
        engine.setEffect(filterById(p.id).effect)
        engine.play(Move(p.title, p.anim), toggle = false)
    }
    Box(Modifier.fillMaxSize()) {
        EngineView(engine, Modifier.fillMaxSize())
        HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(36.dp, 36.dp)).background(Ink).navigationBarsPadding().padding(28.dp, 30.dp, 28.dp, 148.dp)) {
                    Text(PAGES[i].title, style = Title.copy(fontSize = 30.sp, lineHeight = 34.sp))
                    Text(PAGES[i].text, Modifier.padding(top = 10.dp), color = Mist, fontSize = 17.sp, lineHeight = 24.sp)
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(PAGES.size) { val on = it == pager.currentPage; Box(Modifier.size(if (on) 24.dp else 8.dp, 8.dp).clip(CircleShape).background(if (on) Lime else Mist.copy(alpha = .4f))) }
            }
            Spacer(Modifier.height(22.dp))
            val last = pager.currentPage == PAGES.lastIndex
            BigButton(if (last) "Start playing" else "Next", Modifier.fillMaxWidth()) { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
        }
    }
}

@Composable fun HomeScreen(go: (Screen) -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("WobbleCam", style = Title.copy(fontSize = 34.sp))
                Text("Who are we filming with today?", color = Mist, fontSize = 15.sp)
            }
            RoundButton(Icons.Rounded.Settings, "Settings") { go(Screen.Settings) }
        }
        val hero = filterById("pup")
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(36.dp)).background(Color(hero.color)).clickable { go(Screen.Choose(Category.ALL)) }) {
            Box(Modifier.fillMaxWidth().height(236.dp)) {
                FilterArt(filterById("penguin"), Modifier.align(Alignment.BottomStart).size(172.dp))
                FilterArt(filterById("alien"), Modifier.align(Alignment.BottomEnd).size(172.dp))
                FilterArt(hero, Modifier.align(Alignment.BottomCenter).size(236.dp))
            }
            Row(Modifier.fillMaxWidth().background(Ink.copy(alpha = .92f)).padding(20.dp, 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("All filters", fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text("${Catalog.all.size} pals, rides and faces", color = Mist, fontSize = 14.sp)
                }
                BigButton("Start") { go(Screen.Choose(Category.ALL)) }
            }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Sky).clickable { go(Screen.Choose(Category.FACE)) }.padding(18.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Funny Face", color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Black)
                Text("Stretch, shrink, swirl", color = Ink, fontSize = 13.sp, maxLines = 1)
            }
            FilterArt(filterById("bugeyes"), Modifier.size(84.dp))
            FilterArt(filterById("bigmouth"), Modifier.size(84.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Tile("Trending", Icons.Rounded.Whatshot, Coral, Modifier.weight(1f)) { go(Screen.Trending) }
            Tile("Collection", Icons.Rounded.VideoLibrary, Grape, Modifier.weight(1f)) { go(Screen.Collection) }
        }
    }

@Composable private fun Tile(text: String, icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(28.dp)).background(color).clickable(onClick = onClick).padding(18.dp), Arrangement.spacedBy(26.dp)) {
        Icon(icon, null, Modifier.size(34.dp), tint = Ink)
        Text(text, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Black)
    }

@Composable fun ChooseScreen(start: Category, onBack: () -> Unit, onPick: (String) -> Unit) {
    var category by rememberSaveable { mutableStateOf(start) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<Filter?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            runCatching { withContext(Dispatchers.IO) { Catalog.import(context, uri, fileName(context, uri)).also(Thumbs::add) } }
                .onSuccess { Catalog.added.add(0, it) }.onFailure { problem = it.message ?: "That file couldn't be read." }
            busy = false
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar("Choose a filter", onBack)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            for (c in Category.entries) {
                val on = c == category
                Text(c.label, Modifier.clip(CircleShape).background(if (on) Lime else InkSoft).clickable { category = c }.padding(18.dp, 12.dp), color = if (on) Ink else Color.White, fontWeight = FontWeight.Bold)
            }
        }
        LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 40.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (category == Category.MINE) item(key = "add") { AddCard(busy) { pick.launch(arrayOf("*/*")) } }
            items(filtersIn(category), key = { it.id }) { f ->
                Box {
                    FilterCard(f) { onPick(f.id) }
                    if (category == Category.MINE) RoundButton(Icons.Rounded.Delete, "Delete ${f.name}", Modifier.align(Alignment.TopEnd).padding(8.dp)) { removing = f }
                }
            }
        }
    }
    problem?.let { AlertDialog({ problem = null }, { TextButton({ problem = null }) { Text("OK") } }, title = { Text("Couldn't add that character") }, text = { Text(it) }) }
    removing?.let { f ->
        AlertDialog({ removing = null }, { TextButton({ Catalog.remove(f); removing = null }) { Text("Delete", color = Coral) } }, dismissButton = { TextButton({ removing = null }) { Text("Cancel") } },
            title = { Text("Delete ${f.name}?") }, text = { Text("The character will be removed from WobbleCam. Videos you made with it stay.") })
    }
}

@Composable private fun AddCard(busy: Boolean, onClick: () -> Unit) =
    Column(Modifier.clip(RoundedCornerShape(28.dp)).background(InkSoft).clickable(!busy, onClick = onClick).fillMaxWidth().aspectRatio(.86f).padding(16.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        if (busy) CircularProgressIndicator(color = Lime) else Icon(Icons.Rounded.Add, null, Modifier.size(44.dp), tint = Lime)
        Text(if (busy) "Adding…" else "Add a character", Modifier.padding(top = 10.dp), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        if (!busy) Text("GLB or ZIP file", color = Mist, fontSize = 13.sp)
    }

private fun fileName(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "My character"

@Composable fun TrendingScreen(onBack: () -> Unit, onUse: (String) -> Unit) {
    val list = remember { Catalog.all.filter { (it.effect as? Effect.Character)?.moves?.isNotEmpty() == true }.sortedByDescending { it.hot } }
    val engine = rememberEngine()
    val pager = rememberPagerState { list.size }
    LaunchedEffect(pager.currentPage) {
        val f = list[pager.currentPage]
        val e = f.effect as Effect.Character
        engine.stageColor = f.color
        engine.setEffect(e)
        engine.play(e.moves.first(), toggle = false)
    }
    Box(Modifier.fillMaxSize()) {
        EngineView(engine, Modifier.fillMaxSize())
        VerticalPager(pager, Modifier.fillMaxSize()) { i ->
            Box(Modifier.fillMaxSize().navigationBarsPadding().padding(24.dp, 24.dp, 24.dp, 36.dp)) {
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    Text(list[i].name, color = Ink, style = Title.copy(fontSize = 38.sp))
                    Spacer(Modifier.height(14.dp))
                    BigButton("Film with ${list[i].name}", Modifier.fillMaxWidth(), Ink, Color.White) { onUse(list[i].id) }
                    if (i == 0) Text("Swipe up for more", Modifier.fillMaxWidth().padding(top = 12.dp), color = Ink, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                }
            }
        }
        RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.statusBarsPadding().padding(16.dp), onClick = onBack)
    }
}

@Composable fun SettingsScreen(onBack: () -> Unit, onIntro: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TopBar("Settings", onBack)
        SettingRow(Icons.Rounded.CameraAlt, "Permissions", "Camera and microphone access") {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
        SettingRow(Icons.Rounded.Replay, "Watch the intro again", "The three welcome pages", onIntro)
        Text("Faces are tracked on your phone. Videos stay here until you share them.", Modifier.padding(24.dp, 18.dp), color = Mist, fontSize = 14.sp, lineHeight = 20.sp)
        Text("Version ${context.packageManager.getPackageInfo(context.packageName, 0).versionName}", Modifier.padding(horizontal = 24.dp), color = Mist, fontSize = 13.sp)
    }
}

@Composable private fun SettingRow(icon: ImageVector, text: String, sub: String, onClick: () -> Unit) =
    Row(Modifier.padding(16.dp, 6.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(InkSoft).clickable(onClick = onClick).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Lime)
        Spacer(Modifier.width(16.dp))
        Column { Text(text, fontWeight = FontWeight.Bold, fontSize = 17.sp); Text(sub, color = Mist, fontSize = 14.sp) }
    }
