package com.wobblecam.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.provider.Settings
import android.view.Surface
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.camera.core.DisplayOrientedMeteringPointFactory
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wobblecam.app.*
import com.wobblecam.app.gl.GlEngine
import com.wobblecam.app.gl.Placement
import com.wobblecam.app.gl.Still
import com.wobblecam.app.record.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

private val TIMERS = listOf(0, 3, 5, 10)
private fun Context.allowed(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

@Composable fun RecordScreen(filterId: String, store: Store, onBack: () -> Unit, onRecorded: (File, String) -> Unit) {
    val context = LocalContext.current
    var camera by remember { mutableStateOf(context.allowed(Manifest.permission.CAMERA)) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { camera = it; refused = !it }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { camera = context.allowed(Manifest.permission.CAMERA) }
    if (camera) { Studio(filterId, store, onBack, onRecorded); return }
    val star = filterById(filterId); val color = Color(star.color); val ink = inkOn(color)
    StatusInk(ink)
    Column(Modifier.fillMaxSize().background(color).safeDrawingPadding()) {
        RoundButton(Icons.Rounded.Close, "Back", Modifier.padding(14.dp, 10.dp), color = ink.copy(alpha = .12f), ink = ink, onClick = onBack)
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 480.dp).weight(1f).verticalScroll(rememberScrollState()).padding(24.dp, 0.dp, 24.dp, 24.dp), Arrangement.Bottom) {
            FilterArt(star, Modifier.align(Alignment.CenterHorizontally).size(if (LocalWin.current.short) 160.dp else 280.dp))
            Text("${star.name} needs your camera", style = display(34, ink))
            Text("That's how the character gets into your room. Nothing is filmed until you press record.", Modifier.padding(top = 10.dp, bottom = 24.dp), color = ink, fontSize = 17.sp, lineHeight = 24.sp)
            BigButton("Allow camera", Modifier.fillMaxWidth()) { ask.launch(Manifest.permission.CAMERA) }
            if (refused) BigButton("Open phone settings", Modifier.padding(top = 10.dp).fillMaxWidth(), Color.White, Ink) { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Studio(startId: String, store: Store, onBack: () -> Unit, onRecorded: (File, String) -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    val engine = rememberEngine()
    var filterId by rememberSaveable { mutableStateOf(startId) }
    val filter = filterById(filterId); val isFace = filter.effect is Effect.Face
    var front by rememberSaveable { mutableStateOf(isFace) }
    var torch by remember { mutableStateOf(false) }; var hasTorch by remember { mutableStateOf(false) }
    var mic by rememberSaveable { mutableStateOf(context.allowed(Manifest.permission.RECORD_AUDIO)) }
    var trackId by rememberSaveable { mutableStateOf<String?>(null) }
    var phoneTrack by remember { mutableStateOf<Track?>(null) }; var opening by remember { mutableStateOf(false) }
    val track = if (trackId == "phone") phoneTrack else (MEME_TRACKS + TRACKS).find { it.id == trackId }
    var size by rememberSaveable { mutableFloatStateOf(1f) }
    var anim by remember { mutableStateOf<Move?>(null) }
    var music by remember { mutableStateOf(false) }
    var tray by rememberSaveable { mutableStateOf(if (isFace) Tray.SOUNDS else Tray.MOVES) }
    var hint by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(5000); hint = false }
    LaunchedEffect(isFace) { if (isFace && tray == Tray.MOVES) tray = Tray.SOUNDS }
    var notice by remember { mutableStateOf<String?>(null) }
    var recorder by remember { mutableStateOf<Recorder?>(null) }
    var lost by remember { mutableStateOf(false) }
    var showLost by remember { mutableStateOf(false) }
    LaunchedEffect(lost, isFace) { showLost = false; if (lost && !isFace) { delay(1200); showLost = true } }
    var finishing by remember { mutableStateOf(false) }; var seconds by remember { mutableIntStateOf(0) }; var startedAt by remember { mutableLongStateOf(0L) }
    var feed by remember { mutableStateOf<Feed?>(null) }; val camera = feed?.camera
    val sharp = remember { store.sharp }
    var focus by remember { mutableStateOf<Offset?>(null) }; val ring = remember { Animatable(0f) }
    LaunchedEffect(focus) { if (focus != null) { ring.snapTo(1f); ring.animateTo(0f, tween(1100)); focus = null } }
    val player = remember { MusicPlayer() }
    val recording = recorder != null
    val effects = remember { MusicPlayer() }
    var photoMode by rememberSaveable { mutableStateOf(false) }
    var timer by rememberSaveable { mutableIntStateOf(0) }
    var count by remember { mutableIntStateOf(0) }
    var flash by remember { mutableStateOf(false) }

    LaunchedEffect(filterId) { engine.onModelError = { m -> scope.launch { notice = m } }; engine.setEffect(filter.effect); anim = null }
    LaunchedEffect(Unit) { engine.onInView = { seen -> scope.launch { lost = !seen } } }
    LaunchedEffect(size) { engine.scale = size }
    LaunchedEffect(front) { engine.frontCamera = front; engine.resetPosition(); torch = false }
    LaunchedEffect(notice) { if (notice != null) { delay(3500); notice = null } }
    LaunchedEffect(recorder) { seconds = 0; while (recorder != null) { delay(1000); seconds++ } }
    val view = LocalView.current; val shape = LocalConfiguration.current
    val turned = remember(shape) { view.display?.rotation ?: Surface.ROTATION_0 }
    // Phones have the camera lying on its side; on some tablets and foldables it is fitted the other way round.
    LaunchedEffect(turned, camera) { engine.screenTurn = turned; camera?.let { engine.tallPicture = it.cameraInfo.getSensorRotationDegrees(turned) % 180 != 0 } }
    MotionSensor(engine)
    CameraFeed(engine, front, isFace, sharp, turned, { feed = it; hasTorch = it?.camera?.cameraInfo?.hasFlashUnit() == true }) { notice = it }
    LaunchedEffect(track) {
        val t = track
        if (t == null) player.stop() else { val pcm = withContext(Dispatchers.Default) { Music.pcm(t) }; player.play(pcm) }
    }

    fun start() {
        if (recording || finishing) return
        if (tray == Tray.FILTERS) tray = if (isFace) Tray.SOUNDS else Tray.MOVES
        scope.launch {
            val loop = track?.let { withContext(Dispatchers.Default) { Music.pcm(it) } }
            val useMic = mic && context.allowed(Manifest.permission.RECORD_AUDIO)
            runCatching {
                withContext(Dispatchers.IO) { Recorder.create(store.tempFile(), sharp, engine.turn, useMic, loop).also { it.start(); engine.startEncoding(it.surface, it.width, it.height, it.lying) } }
            }.onSuccess { recorder = it; startedAt = System.currentTimeMillis(); if (loop != null) player.play(loop) }
                .onFailure { notice = "This phone couldn't start recording. Close other camera apps and try again." }
        }
    }
    fun stop(minMs: Long = 900) {
        val r = recorder ?: return
        if (finishing || System.currentTimeMillis() - startedAt < minMs) return
        finishing = true
        scope.launch {
            val file = withContext(Dispatchers.IO) { engine.stopEncoding(); r.stop() }
            recorder = null; finishing = false
            if (file != null) onRecorded(file, filterId) else notice = "The video didn't record. Please try again."
        }
    }

    fun sound(pcm: ShortArray) { effects.play(pcm, loop = false); recorder?.addSound(pcm) }
    var shooting by remember { mutableStateOf(false) }
    fun keep(photo: Bitmap) {
        scope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { store.savePhoto(photo) }.getOrNull() }
            shooting = false
            notice = when { saved == null -> "Couldn't save the photo. Free up some storage and try again."; saved.second -> "Photo saved to your gallery and My videos"; else -> "Photo saved to My videos" }
        }
    }
    /** A real photo from the camera with the character drawn into it, or the live picture where the phone can't do both. */
    fun shoot() {
        if (shooting) return
        shooting = true
        scope.launch { flash = true; delay(90); flash = false }
        val still = feed?.still
        if (still == null) { engine.takePhoto(null, ::keep); return }
        var pose = engine.rotation
        still.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureStarted() { pose = engine.rotation }
            override fun onCaptureSuccess(image: ImageProxy) {
                val mirrored = front
                scope.launch { val shot = withContext(Dispatchers.Default) { runCatching { Still.from(image, mirrored, pose) }.getOrNull().also { image.close() } }; engine.takePhoto(shot, ::keep) }
            }
            override fun onError(e: ImageCaptureException) { engine.takePhoto(null, ::keep) }
        })
    }
    fun go() { if (photoMode) shoot() else start() }
    LaunchedEffect(count) { if (count > 0) { delay(1000); if (count == 1) { count = 0; go() } else count-- } }

    BackHandler(recording || count > 0) { if (count > 0) count = 0 else stop() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { count = 0; stop(0); player.stop(); effects.stop() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { track?.let { t -> scope.launch { player.play(withContext(Dispatchers.Default) { Music.pcm(t) }) } } }
    val activity = LocalActivity.current
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); player.stop(); effects.stop() }
    }
    val pickSong = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            opening = true
            runCatching { withContext(Dispatchers.IO) { PhoneMusic.read(context, uri, fileName(context, uri).substringBeforeLast('.')) } }
                .onSuccess { phoneTrack = it; trackId = "phone"; music = false }.onFailure { music = false; notice = "That song couldn't be opened. Try an MP3 or M4A file." }
            opening = false
        }
    }
    val askMic = rememberLauncherForActivityResult(RequestPermission()) { mic = it; if (!it) notice = "Microphone is off. You can allow it in phone settings." }

    val tint = Color(filter.color); val idle = !recording && count == 0
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding(), Alignment.Center) {
        // The preview is exactly what gets recorded: 9:16, nothing cropped later. On tablets, foldables and in split
        // screen the camera keeps the shape of a phone, in the middle.
        val seen = minOf(maxWidth, maxHeight * 9f / 16f); val low = maxHeight < 600.dp
        val below = maxHeight - seen * 16f / 9f; val tallness = seen * 16f / 9f; val density = LocalDensity.current
        Box(Modifier.width(maxOf(seen, minOf(maxWidth, 340.dp))).fillMaxHeight()) {
            EngineView(engine, Modifier.align(Alignment.TopCenter).width(seen).aspectRatio(9f / 16f).clip(RoundedCornerShape(28.dp)).pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ -> val (ux, uy) = Placement.upOnScreen(engine.turn); size = (size * zoom).coerceIn(.4f, 2.4f); engine.extraYaw += (pan.x * uy + pan.y * ux) * .4f }
            }.pointerInput(camera, isFace) {
                // A tap puts the character there, and makes that part of the picture sharp and bright.
                detectTapGestures { p ->
                    if (!isFace) engine.placeAt(p.x / this.size.width, p.y / this.size.height)
                    focus = p; hint = false
                    val c = camera ?: return@detectTapGestures; val screen = view.display ?: return@detectTapGestures
                    val point = DisplayOrientedMeteringPointFactory(screen, c.cameraInfo, this.size.width.toFloat(), this.size.height.toFloat()).createPoint(p.x, p.y)
                    runCatching { c.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(point).setAutoCancelDuration(5, TimeUnit.SECONDS).build()) }
                }
            })
            focus?.let { f ->
                val k = ring.value
                Box(Modifier.align(Alignment.TopCenter).width(seen).aspectRatio(9f / 16f)) { Box(Modifier.offset { IntOffset((f.x - 36.dp.toPx()).toInt(), (f.y - 36.dp.toPx()).toInt()) }.size(72.dp).graphicsLayer { alpha = (k * 2).coerceAtMost(1f); scaleX = 1 + k * .25f; scaleY = (1 + k * .25f) * if (isFace) 1f else .42f }.border(3.dp, Sun, CircleShape)) }
            }

            // Top: leave, music, turn the camera round. While filming just the clock.
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (recording) Text("%d:%02d".format(seconds / 60, seconds % 60), Modifier.weight(1f).wrapContentWidth().clip(CircleShape).background(Record).padding(18.dp, 9.dp), style = display(19, Color.White))
                else {
                    RoundButton(Icons.Rounded.Close, "Close camera", color = Glass, ink = Color.White, onClick = onBack)
                    Box(Modifier.weight(1f).padding(horizontal = 10.dp), Alignment.Center) {
                        val on = track != null; val ink = if (on) inkOn(tint) else Color.White
                        Row(Modifier.press(CircleShape, if (on) tint else Glass) { music = true }.heightIn(min = 48.dp).padding(18.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.MusicNote, null, Modifier.size(20.dp), tint = ink); Spacer(Modifier.width(8.dp))
                            Text(track?.name ?: "Add music", color = ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    RoundButton(Icons.Rounded.Cameraswitch, "Flip", color = Glass, ink = Color.White) { front = !front }
                }
            }

            // Right: camera settings, each with its name where there is room for it.
            if (idle && !shooting) CalmText(1f) {
                Column(Modifier.align(Alignment.TopEnd).padding(top = 72.dp, end = 12.dp), Arrangement.spacedBy(if (low) 6.dp else 10.dp), Alignment.CenterHorizontally) {
                    RailButton(if (mic) Icons.Rounded.Mic else Icons.Rounded.MicOff, if (mic) "Mic on" else "Mic off", !low) { if (mic) mic = false else if (context.allowed(Manifest.permission.RECORD_AUDIO)) mic = true else askMic.launch(Manifest.permission.RECORD_AUDIO) }
                    RailButton(Icons.Rounded.Timer, if (timer > 0) "$timer sec" else "Timer", !low, timer > 0) { timer = TIMERS[(TIMERS.indexOf(timer) + 1) % TIMERS.size] }
                    if (hasTorch) RailButton(if (torch) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff, "Flash", !low, torch) { torch = !torch; camera?.cameraControl?.enableTorch(torch) }
                    if (!isFace) RailButton(Icons.Rounded.CenterFocusStrong, "Center", !low) { engine.resetPosition() }
                }
            }

            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (notice == null && showLost) Box(Modifier.padding(bottom = 10.dp).press(CircleShape, Color.White) { engine.resetPosition() }.heightIn(min = 48.dp).padding(22.dp, 10.dp), Alignment.Center) { Text("Bring ${filter.name} back", style = display(17, Ink), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                else (notice ?: if (hint && !isFace && !recording) "Tap to put me on the floor or a table" else null)?.let { Text(it, Modifier.padding(24.dp, 10.dp).clip(RoundedCornerShape(18.dp)).background(Glass).padding(18.dp, 10.dp), color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center) }
                if (!isFace) Joystick(Modifier.align(Alignment.Start).padding(start = 14.dp, bottom = 6.dp), if (low) 76.dp else 100.dp) { x, y -> engine.joyX = x; engine.joyY = y }

                Column(Modifier.fillMaxWidth().onSizeChanged { engine.covered = ((with(density) { it.height.toDp() } - below) / tallness).coerceIn(0f, .45f) }.background(Brush.verticalGradient(0f to Color.Transparent, .3f to Color(0xB8000000), .6f to Color.Black)).padding(top = 16.dp, bottom = if (low) 0.dp else 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // One row that changes with the tab at the bottom.
                    Box(Modifier.fillMaxWidth().heightIn(min = 70.dp), Alignment.CenterStart) {
                        when (tray) {
                            Tray.FILTERS -> {
                                val list = Catalog.all; val state = rememberLazyListState((list.indexOfFirst { it.id == filterId } - 2).coerceAtLeast(0))
                                LazyRow(state = state, contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(list, key = { it.id }) { f ->
                                        val on = f.id == filterId
                                        Box(Modifier.size(68.dp).border(3.dp, if (on) Color.White else Color.Transparent, CircleShape).padding(6.dp).press(CircleShape, Color(f.color)) { if ((f.effect is Effect.Face) != isFace) front = f.effect is Effect.Face; filterId = f.id }.semantics { contentDescription = f.name; selected = on }) { FilterArt(f, Modifier.fillMaxSize().padding(1.dp)) }
                                    }
                                }
                            }
                            Tray.MOVES -> LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items((filter.effect as? Effect.Character)?.moves.orEmpty()) { a ->
                                    val on = a == anim
                                    Chip(a.label, if (on) tint else ChipGlass, if (on) inkOn(tint) else Color.White) { engine.play(a); anim = if (on) null else a; if (!on) (filter.effect as Effect.Character).pack.sound(a)?.let(::sound) }
                                }
                            }
                            Tray.SOUNDS -> LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(Memes.all, key = { it.id }) { m -> Chip(m.label, ChipGlass, Color.White, Icons.AutoMirrored.Rounded.VolumeUp) { scope.launch { sound(withContext(Dispatchers.Default) { m.pcm }) } } }
                            }
                        }
                    }
                    CalmText(1.1f) {
                        Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(20.dp, if (low) 4.dp else 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            val step = SIZES.minBy { kotlin.math.abs(it.second - size) }
                            SideButton(Icons.Rounded.AspectRatio, "Size ${step.first}", idle && !isFace, "Change size") { size = SIZES[(SIZES.indexOf(step) + 1) % SIZES.size].second }
                            Shutter(tint, recording, finishing || shooting, photoMode, if (recording) "Stop recording" else if (count > 0) "Cancel timer" else if (photoMode) "Take photo" else "Start recording", if (low) 68.dp else 84.dp) { if (recording) stop() else if (count > 0) count = 0 else if (timer > 0) count = timer else go() }
                            SideButton(if (photoMode) Icons.Rounded.PhotoCamera else Icons.Rounded.Videocam, if (photoMode) "Photo" else "Video", idle, "Switch between photo and video") { photoMode = !photoMode }
                        }
                    }
                    CalmText(1.2f) {
                        Row(Modifier.padding(bottom = 2.dp), Arrangement.spacedBy(2.dp)) {
                            for (t in Tray.entries) if (!(t == Tray.MOVES && isFace) && !(t == Tray.FILTERS && recording)) {
                                val on = t == tray
                                Box(Modifier.clip(CircleShape).semantics { selected = on }.clickable(role = Role.Tab) { tray = t }.heightIn(min = 44.dp).padding(16.dp, 6.dp), Alignment.Center) { Text(t.label, style = display(17, if (on) Color.White else Color(0xFF9A94AE)), maxLines = 1) }
                            }
                        }
                    }
                }
            }
            if (count > 0) Text("$count", Modifier.align(Alignment.Center), style = display(190, Color.White))
        }
    }

    if (flash) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = .6f)))
    if (music) ModalBottomSheet({ music = false }, containerColor = Color.White, contentColor = Ink, sheetMaxWidth = 560.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 0.dp, 20.dp, 32.dp)) {
            Text("Add music", style = display(32))
            @Composable fun row(id: String?, name: String, mood: String) {
                val on = id == trackId; val ink = if (on) inkOn(tint) else Ink
                Row(Modifier.padding(vertical = 3.dp).fillMaxWidth().press(RoundedCornerShape(20.dp), if (on) tint else Fog) { trackId = id }.semantics { selected = on }.heightIn(min = 58.dp).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (id == null) Icons.Rounded.MusicOff else if (on) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow, null, tint = ink); Spacer(Modifier.width(14.dp))
                    Text(name, Modifier.weight(1f), color = ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Spacer(Modifier.width(10.dp))
                    Text(mood, color = if (on) ink else Mist, fontSize = 14.sp, maxLines = 1)
                }
            }
            BigButton(if (opening) "Opening…" else "Use a song from this phone", Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp), icon = Icons.Rounded.LibraryMusic, enabled = !opening) { pickSong.launch(arrayOf("audio/*")) }
            row(null, "No music", ""); phoneTrack?.let { row(it.id, it.name, it.mood) }
            Text("Meme music", Modifier.padding(top = 20.dp, bottom = 6.dp), style = display(20)); MEME_TRACKS.forEach { row(it.id, it.name, it.mood) }
            Text("More beats", Modifier.padding(top = 20.dp, bottom = 6.dp), style = display(20)); TRACKS.forEach { row(it.id, it.name, it.mood) }
        }
    }
}

private enum class Tray(val label: String) { FILTERS("Filters"), MOVES("Moves"), SOUNDS("Sounds") }
private val SIZES = listOf("S" to .65f, "M" to 1f, "L" to 1.5f)
private val Glass = Color(0x80140B30)
private val ChipGlass = Color(0xFF33294F)

@Composable private fun RailButton(icon: ImageVector, label: String, named: Boolean, on: Boolean = false, onClick: () -> Unit) =
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.press(CircleShape, if (on) Sun else Glass, onClick = onClick).size(48.dp), Alignment.Center) { Icon(icon, label, Modifier.size(24.dp), tint = if (on) Ink else Color.White) }
        if (named) Text(label, Modifier.padding(top = 3.dp).clearAndSetSemantics { }, style = LocalTextStyle.current.copy(shadow = Shadow(Color(0xB3000000), blurRadius = 8f)), color = Color.White, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }

/** The record button. Its ring has the colour of whoever is being filmed. */
@Composable private fun Shutter(tint: Color, recording: Boolean, finishing: Boolean, photo: Boolean, label: String, size: Dp, onClick: () -> Unit) {
    val k by animateFloatAsState(if (recording) 1f else 0f, spring(.6f, 500f), label = "shutter")
    Box(Modifier.press(CircleShape, Color.Transparent, !finishing, onClick = onClick).semantics { contentDescription = label }.size(size).border(size * .07f, tint, CircleShape), Alignment.Center) {
        if (finishing) CircularProgressIndicator(color = Color.White)
        else Box(Modifier.size(size * (.74f - .36f * k.coerceIn(0f, 1.1f))).clip(RoundedCornerShape(percent = (50 - 28 * k).toInt().coerceIn(10, 50))).background(if (photo) Color.White else Record))
    }
}

/** The buttons either side of the shutter. They keep their place, unseen, while filming. */
@Composable private fun SideButton(icon: ImageVector, label: String, shown: Boolean, action: String, onClick: () -> Unit) =
    Column(Modifier.width(76.dp).graphicsLayer { alpha = if (shown) 1f else 0f }.clip(RoundedCornerShape(20.dp)).clickable(shown, action, Role.Button, onClick).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(28.dp), tint = Color.White); Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }

@Composable private fun Chip(text: String, color: Color, ink: Color, icon: ImageVector? = null, onClick: () -> Unit) =
    Row(Modifier.press(CircleShape, color, onClick = onClick).heightIn(min = 52.dp).padding(20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = Sun); Spacer(Modifier.width(8.dp)) }
        Text(text, style = display(17, ink), maxLines = 1)
    }

/** Feeds phone rotation to the engine so the character stays put in the room while the camera turns. */
@Composable private fun MotionSensor(engine: GlEngine) {
    val context = LocalContext.current; val screen = LocalView.current
    DisposableEffect(engine) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val raw = FloatArray(16); SensorManager.getRotationMatrixFromVector(raw, e.values)
                // Sensors think in the device's own upright position. A turned screen differs from that.
                val m = FloatArray(16)
                when (screen.display?.rotation ?: Surface.ROTATION_0) {
                    Surface.ROTATION_0 -> raw.copyInto(m)
                    Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(raw, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, m)
                    Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(raw, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, m)
                    else -> SensorManager.remapCoordinateSystem(raw, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, m)
                }
                engine.rotation = m
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        val gyro = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { engine.turning += (kotlin.math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]) - engine.turning) * .2f }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { manager.registerListener(gyro, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { manager.unregisterListener(listener); manager.unregisterListener(gyro) }
    }
}

@Composable private fun Joystick(modifier: Modifier, width: Dp, onMove: (Float, Float) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(Unit) { onDispose { onMove(0f, 0f) } }
    Box(modifier.size(width).clip(CircleShape).background(Glass).border(2.dp, Color(0x59FFFFFF), CircleShape).pointerInput(Unit) {
        val r = this.size.width / 2f * .62f
        fun end() { knob = Offset.Zero; onMove(0f, 0f) }
        fun at(p: Offset) { val d = p - Offset(this.size.width / 2f, this.size.height / 2f); val l = d.getDistance(); knob = if (l > r) d * (r / l) else d; onMove(knob.x / r, -knob.y / r) }
        detectDragGestures({ at(it) }, ::end, ::end) { c, _ -> c.consume(); at(c.position) }
    }, Alignment.Center) {
        Box(Modifier.offset { IntOffset(knob.x.toInt(), knob.y.toInt()) }.size(width * .46f).clip(CircleShape).background(Color.White), Alignment.Center) { Icon(Icons.Rounded.OpenWith, "Move the character", tint = Ink) }
    }
}
