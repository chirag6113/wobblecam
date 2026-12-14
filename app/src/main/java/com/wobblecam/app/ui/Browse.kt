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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wobblecam.app.*
import com.wobblecam.app.notify.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable fun HomeScreen(go: (Screen) -> Unit) = Column(Modifier.fillMaxSize().background(Paper)) {
    Column(Modifier.weight(1f).statusBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(24.dp)) {
        Row(Modifier.fillMaxWidth().padding(20.dp, 10.dp, 16.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(buildAnnotatedString { append("Wobble"); withStyle(SpanStyle(Violet)) { append("Cam") } }, Modifier.weight(1f), style = Title.copy(fontSize = 30.sp))
            RoundButton(Icons.Rounded.Settings, "Settings", light = true) { go(Screen.Settings) }
        }
        Hero { go(Screen.Record(it)) }
        for (c in listOf(Category.VIRAL, Category.CATS, Category.FESTIVE, Category.ANIME, Category.RIDES, Category.PALS, Category.MONSTERS, Category.SPOOKY, Category.FACE)) {
            val list = filtersIn(c)
            if (list.isNotEmpty()) Column {
                Row(Modifier.fillMaxWidth().clickable { go(Screen.Choose(c)) }.padding(20.dp, 4.dp, 20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.label, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Black)
                    Text("See all", color = Violet, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(list.take(12), key = { it.id }) { f -> FilterCard(f, Modifier.width(112.dp), small = true) { go(Screen.Record(f.id)) } }
                }
            }
        }
    }
    Surface(color = Color.White, shadowElevation = 14.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(70.dp), verticalAlignment = Alignment.CenterVertically) {
            BarButton("Home", Icons.Rounded.Home, true) {}
            BarButton("Filters", Icons.Rounded.GridView) { go(Screen.Choose(Category.ALL)) }
            Box(Modifier.padding(horizontal = 8.dp).size(58.dp).clip(CircleShape).background(Violet).clickable(role = Role.Button) { go(Screen.Record(filtersIn(Category.VIRAL).first().id)) }, Alignment.Center) { Icon(Icons.Rounded.Videocam, "Open camera", Modifier.size(30.dp), tint = Color.White) }
            BarButton("Trending", Icons.Rounded.Whatshot) { go(Screen.Trending) }
            BarButton("My videos", Icons.Rounded.VideoLibrary) { go(Screen.Collection) }
        }
    }
}

@Composable private fun RowScope.BarButton(text: String, icon: ImageVector, on: Boolean = false, onClick: () -> Unit) =
    Column(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab, onClick = onClick), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(25.dp), tint = if (on) Violet else Mist); Text(text, color = if (on) Violet else Mist, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }

/** A live 3D stage: the biggest characters dance here, one after another. */
@Composable private fun Hero(onFilm: (String) -> Unit) {
    val stars = remember { filtersIn(Category.VIRAL).take(6) }
    val engine = rememberEngine(); val pager = rememberPagerState { stars.size }; val star = stars[pager.currentPage]
    LaunchedEffect(pager.currentPage) {
        val e = star.effect as? Effect.Character ?: return@LaunchedEffect
        engine.stageClose = true; engine.stageColor = star.color; engine.setEffect(e); engine.play(e.moves.first(), toggle = false)
    }
    LaunchedEffect(Unit) { while (true) { delay(6000); if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % stars.size) } }
    Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color.White)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.12f).background(Color(star.color))) {
            EngineView(engine, Modifier.fillMaxSize())
            HorizontalPager(pager, Modifier.fillMaxSize()) { i -> Box(Modifier.fillMaxSize().clickable { onFilm(stars[i].id) }) }
            Dots(stars.size, pager.currentPage, Modifier.align(Alignment.BottomCenter).padding(12.dp), Color.White)
        }
        Row(Modifier.fillMaxWidth().padding(18.dp, 14.dp, 14.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(star.name, fontSize = 21.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("Trending now", color = Mist, fontSize = 14.sp) }
            BigButton("Film now", icon = Icons.Rounded.Videocam) { onFilm(star.id) }
        }
    }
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
                Text(c.label, Modifier.clip(CircleShape).background(if (on) Violet else Color.White).clickable { category = c }.padding(18.dp, 11.dp), color = if (on) Color.White else Ink, fontWeight = FontWeight.Bold)
            }
        }
        LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 40.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (category == Category.MINE) item(key = "add") { AddCard(busy) { pick.launch(arrayOf("*/*")) } }
            items(filtersIn(category), key = { it.id }) { f ->
                Box {
                    FilterCard(f) { onPick(f.id) }
                    if (category == Category.MINE) RoundButton(Icons.Rounded.Delete, "Delete ${f.name}", modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) { removing = f }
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
    Column(Modifier.clip(RoundedCornerShape(28.dp)).background(Lilac).clickable(!busy, onClick = onClick).fillMaxWidth().aspectRatio(.8f).padding(16.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        if (busy) CircularProgressIndicator() else Icon(Icons.Rounded.Add, null, Modifier.size(44.dp), tint = Violet)
        Text(if (busy) "Adding…" else "Add a character", Modifier.padding(top = 10.dp), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        if (!busy) Text("GLB or ZIP file", color = Mist, fontSize = 13.sp)
    }

internal fun fileName(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "My character"

@Composable fun TrendingScreen(onBack: () -> Unit, onUse: (String) -> Unit) {
    val list = remember { Catalog.all.filter { (it.effect as? Effect.Character)?.moves?.isNotEmpty() == true } }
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
            Box(Modifier.fillMaxSize().navigationBarsPadding().padding(16.dp)) {
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color.White).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(list[i].name, style = Title.copy(fontSize = 30.sp)); Text(if (i == 0) "Swipe up for more" else "${i + 1} of ${list.size}", Modifier.padding(top = 2.dp, bottom = 14.dp), color = Mist)
                    BigButton("Film with ${list[i].name}", Modifier.fillMaxWidth(), icon = Icons.Rounded.Videocam) { onUse(list[i].id) }
                }
            }
        }
        RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.statusBarsPadding().padding(16.dp), light = true, onClick = onBack)
    }
}

@Composable fun SettingsScreen(reminders: Reminders, onBack: () -> Unit, onIntro: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TopBar("Settings", onBack)
        SettingRow(Icons.Rounded.CameraAlt, "Permissions", "Camera and microphone access") {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
        NotesSettings(reminders)
        SettingRow(Icons.Rounded.Replay, "Watch the intro again", "See the three welcome pages", onClick = onIntro)
        Text("Faces are tracked on your phone. Videos stay here until you share them.", Modifier.padding(24.dp, 18.dp), color = Mist, fontSize = 14.sp, lineHeight = 20.sp)
        Text("Version ${context.packageManager.getPackageInfo(context.packageName, 0).versionName}", Modifier.padding(horizontal = 24.dp), color = Mist, fontSize = 13.sp)
    }
}

@Composable fun SettingRow(icon: ImageVector, text: String, sub: String, end: @Composable () -> Unit = {}, onClick: () -> Unit) =
    Row(Modifier.padding(16.dp, 6.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White).clickable(onClick = onClick).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Violet)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) { Text(text, fontWeight = FontWeight.Bold, fontSize = 17.sp); Text(sub, color = Mist, fontSize = 14.sp) }
        end()
    }
