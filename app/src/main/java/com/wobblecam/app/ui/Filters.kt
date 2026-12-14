package com.wobblecam.app.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wobblecam.app.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable fun ChooseScreen(start: Category, onPick: (String) -> Unit) {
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
    val space = tabSpace(); val left = space.calculateLeftPadding(LayoutDirection.Ltr)
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().padding(start = left)) {
        TopBar("Filters")
        LazyRow(state = rememberLazyListState((Category.entries.indexOf(start) - 1).coerceAtLeast(0)), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Category.entries) { c ->
                val on = c == category
                Box(Modifier.press(CircleShape, if (on) Ink else Fog) { category = c }.semantics { selected = on }.heightIn(min = 46.dp).padding(18.dp, 10.dp), Alignment.Center) { Text(c.label, color = if (on) Color.White else Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
            }
        }
        LazyVerticalGrid(GridCells.Adaptive(if (LocalWin.current.width >= 600.dp) 148.dp else 84.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 10.dp, 20.dp, space.calculateBottomPadding() + 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (category == Category.MINE) item(key = "add") { AddTile(busy) { pick.launch(arrayOf("*/*")) } }
            items(filtersIn(category), key = { it.id }) { f ->
                Box {
                    PopTile(f, Modifier.fillMaxWidth()) { onPick(f.id) }
                    if (category == Category.MINE) RoundButton(Icons.Rounded.Delete, "Delete ${f.name}", Modifier.align(Alignment.TopEnd), color = Color.White) { removing = f }
                }
            }
        }
    }
    problem?.let { AlertDialog({ problem = null }, { TextButton({ problem = null }) { Text("OK", fontWeight = FontWeight.Bold) } }, title = { Text("Couldn't add that character", style = display(24)) }, text = { Text(it) }, shape = RoundedCornerShape(28.dp), containerColor = Color.White) }
    removing?.let { f -> Confirm("Delete ${f.name}?", "The character will be removed from WobbleCam. Videos you made with it stay.", "Delete", "Cancel", { Catalog.remove(f); removing = null }) { removing = null } }
}

@Composable private fun AddTile(busy: Boolean, onClick: () -> Unit) = Column {
    Box(Modifier.fillMaxWidth().aspectRatio(.94f), Alignment.BottomCenter) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(.8f).press(RoundedCornerShape(24.dp), Sun, !busy, "Add a character", onClick = onClick), Alignment.Center) {
            if (busy) CircularProgressIndicator() else Icon(Icons.Rounded.Add, null, Modifier.size(44.dp), tint = Ink)
        }
    }
    Text(if (busy) "Adding…" else "Add your own", Modifier.padding(start = 4.dp, top = 8.dp), fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (!busy) Text("GLB or ZIP file", Modifier.padding(start = 4.dp), color = Mist, fontSize = 13.sp, maxLines = 2)
}

internal fun fileName(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "My character"

/** One character at a time, full screen. Swipe for the next one, tap to see what else it can do. */
@Composable fun TrendingScreen(onUse: (String) -> Unit) {
    val list = remember { Catalog.all.filter { (it.effect as? Effect.Character)?.moves?.isNotEmpty() == true } }
    val engine = rememberEngine()
    val pager = rememberPagerState { list.size }
    var move by remember { mutableIntStateOf(0) }
    val now = list[pager.currentPage]; val moves = (now.effect as Effect.Character).moves
    LaunchedEffect(pager.currentPage) {
        move = 0
        engine.stageClose = false; engine.stageColor = now.color; engine.setEffect(now.effect); engine.play(moves.first(), toggle = false)
    }
    val space = tabSpace(); val wide = LocalWin.current.wide; val ink = inkOn(Color(now.color))
    StatusInk(ink)
    Box(Modifier.fillMaxSize().background(Color(now.color))) {
        EngineView(engine, Modifier.fillMaxSize())
        VerticalPager(pager, Modifier.fillMaxSize()) { i ->
            Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Next move") { if (i == pager.currentPage) { move = (move + 1) % moves.size; engine.play(moves[move], toggle = false) } }) {
                Column(Modifier.statusBarsPadding().padding(start = space.calculateLeftPadding(LayoutDirection.Ltr)).padding(22.dp, 16.dp)) {
                    val mine = inkOn(Color(list[i].color))
                    Text(list[i].name, style = display(if (LocalWin.current.short) 36 else 50, mine), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (i == pager.currentPage) moves[move].label else "", Modifier.padding(top = 4.dp), color = mine, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).padding(space).padding(20.dp, 0.dp, 20.dp, if (wide) 24.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!LocalWin.current.short) Text("Tap to see moves, swipe up for more", Modifier.padding(bottom = 12.dp), color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            FilmButton("Film with ${now.name}", Modifier.widthIn(max = 420.dp)) { onUse(now.id) }
        }
    }
}
