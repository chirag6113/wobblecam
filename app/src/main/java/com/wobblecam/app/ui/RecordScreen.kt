package com.wobblecam.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.wobblecam.app.record.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

private val TIMERS = listOf(0, 3, 5, 10)
private fun Context.allowed(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

@Composable fun RecordScreen(filterId: String, store: Store, onBack: () -> Unit, onRecorded: (File, String) -> Unit) {
    val context = LocalContext.current
    var camera by remember { mutableStateOf(context.allowed(Manifest.permission.CAMERA)) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { camera = it; refused = !it }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { camera = context.allowed(Manifest.permission.CAMERA) }
    if (camera) { Studio(filterId, store, onBack, onRecorded); return }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TopBar("", onBack)
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            FilterArt(filterById(filterId), Modifier.size(200.dp))
            Text("Camera access needed", style = Title, textAlign = TextAlign.Center)
            Text("${filterById(filterId).name} appears in your camera view, so WobbleCam needs to use the camera.", Modifier.padding(top = 8.dp, bottom = 24.dp), color = Mist, textAlign = TextAlign.Center, lineHeight = 22.sp)
            BigButton("Allow camera", Modifier.fillMaxWidth()) { ask.launch(Manifest.permission.CAMERA) }
            if (refused) TextButton({ context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }) { Text("Open phone settings") }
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
    var camera by remember { mutableStateOf<Camera?>(null) }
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
    MotionSensor(engine)
    CameraFeed(engine, front, isFace, { camera = it; hasTorch = it?.cameraInfo?.hasFlashUnit() == true }) { notice = it }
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
                withContext(Dispatchers.IO) { Recorder(store.tempFile(), 720, 1280, engine.turn, useMic, loop).also { it.start(); engine.startEncoding(it.surface, 720, 1280) } }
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
    fun shoot() = engine.takePhoto { photo ->
        scope.launch {
            flash = true
            val saved = withContext(Dispatchers.IO) { runCatching { store.savePhoto(photo) }.getOrNull() }
            flash = false
            notice = when { saved == null -> "Couldn't save the photo. Free up some storage and try again."; saved.second -> "Photo saved to your gallery and My videos"; else -> "Photo saved to My videos" }
        }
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

    Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        // The preview is exactly what gets recorded: 9:16, nothing cropped later.
        EngineView(engine, Modifier.align(Alignment.TopCenter).fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(24.dp)).pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ -> val (ux, uy) = Placement.upOnScreen(engine.turn); size = (size * zoom).coerceIn(.4f, 2.4f); engine.extraYaw += (pan.x * uy + pan.y * ux) * .4f }
        })

        // Top: leave, music, and while filming just the clock.
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (recording) { Spacer(Modifier.weight(1f)); Text("%d:%02d".format(seconds / 60, seconds % 60), Modifier.clip(CircleShape).background(Red).padding(16.dp, 8.dp), color = Color.White, fontWeight = FontWeight.Black); Spacer(Modifier.weight(1f)) }
            else {
                RoundButton(Icons.Rounded.Close, "Close camera", onClick = onBack)
                Spacer(Modifier.weight(1f))
                Row(Modifier.height(46.dp).widthIn(max = 190.dp).clip(CircleShape).background(if (track != null) Color.White else Glass).clickable(role = Role.Button) { music = true }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    val ink = if (track != null) Violet else Color.White
                    Icon(Icons.Rounded.MusicNote, null, Modifier.size(20.dp), tint = ink); Spacer(Modifier.width(6.dp))
                    Text(track?.name ?: "Add music", color = ink, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f)); Spacer(Modifier.width(48.dp))
            }
        }

        // Right: camera settings, each with its name.
        if (!recording && count == 0) Column(Modifier.align(Alignment.TopEnd).padding(top = 72.dp, end = 10.dp).clip(RoundedCornerShape(28.dp)).background(Glass).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            RailButton(Icons.Rounded.Cameraswitch, "Flip") { front = !front }
            RailButton(if (mic) Icons.Rounded.Mic else Icons.Rounded.MicOff, if (mic) "Mic on" else "Mic off", mic) { if (mic) mic = false else if (context.allowed(Manifest.permission.RECORD_AUDIO)) mic = true else askMic.launch(Manifest.permission.RECORD_AUDIO) }
            RailButton(Icons.Rounded.Timer, if (timer > 0) "$timer sec" else "Timer", timer > 0) { timer = TIMERS[(TIMERS.indexOf(timer) + 1) % TIMERS.size] }
            if (hasTorch) RailButton(if (torch) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff, "Flash", torch) { torch = !torch; camera?.cameraControl?.enableTorch(torch) }
            if (!isFace) RailButton(Icons.Rounded.CenterFocusStrong, "Center") { engine.resetPosition() }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (notice == null && showLost) Text("Bring ${filter.name} back", Modifier.padding(bottom = 10.dp).clip(CircleShape).background(Color.White).clickable(role = Role.Button) { engine.resetPosition() }.padding(20.dp, 12.dp), color = Violet, fontWeight = FontWeight.ExtraBold)
            else (notice ?: if (hint && !isFace && !recording) "Pinch to resize. Drag to turn." else null)?.let { Text(it, Modifier.padding(24.dp, 10.dp).clip(RoundedCornerShape(16.dp)).background(Glass).padding(16.dp, 10.dp), color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center) }
            if (!isFace) Joystick(Modifier.align(Alignment.Start).padding(start = 16.dp, bottom = 10.dp)) { x, y -> engine.joyX = x; engine.joyY = y }

            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, .22f to Color(0xCC000000), .5f to Color.Black)).padding(top = 14.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // One row that changes with the tab under it.
                Box(Modifier.fillMaxWidth().height(74.dp), Alignment.CenterStart) {
                    when (tray) {
                        Tray.FILTERS -> {
                            val list = Catalog.all; val state = rememberLazyListState((list.indexOfFirst { it.id == filterId } - 2).coerceAtLeast(0))
                            LazyRow(state = state, contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(list, key = { it.id }) { f -> val on = f.id == filterId
                                    Box(Modifier.size(66.dp).border(3.dp, if (on) Color.White else Color.Transparent, CircleShape).padding(5.dp).clip(CircleShape).background(Color(f.color)).semantics { contentDescription = f.name }.clickable(role = Role.Button) { if ((f.effect is Effect.Face) != isFace) front = f.effect is Effect.Face; filterId = f.id }) { FilterArt(f, Modifier.fillMaxSize().padding(2.dp)) }
                                }
                            }
                        }
                        Tray.MOVES -> LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items((filter.effect as? Effect.Character)?.moves.orEmpty()) { a -> val on = a == anim
                                Chip(a.label, on) { engine.play(a); anim = if (on) null else a; if (!on) (filter.effect as Effect.Character).pack.sound(a)?.let(::sound) }
                            }
                        }
                        Tray.SOUNDS -> LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(Memes.all, key = { it.id }) { m -> Chip(m.label, false, Icons.AutoMirrored.Rounded.VolumeUp) { scope.launch { sound(withContext(Dispatchers.Default) { m.pcm }) } } }
                        }
                    }
                }
                Row(Modifier.padding(top = 4.dp, bottom = 6.dp), Arrangement.spacedBy(4.dp)) {
                    for (t in Tray.entries) if (!(t == Tray.MOVES && isFace) && !(t == Tray.FILTERS && recording)) Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Tab) { tray = t }.padding(16.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t.label, color = if (t == tray) Color.White else Color(0xFFA7A3BA), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        Box(Modifier.padding(top = 4.dp).size(18.dp, 3.dp).clip(CircleShape).background(if (t == tray) Color.White else Color.Transparent))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    val idle = !recording && count == 0
                    SideButton(if (photoMode) Icons.Rounded.PhotoCamera else Icons.Rounded.Videocam, if (photoMode) "Photo" else "Video", idle, "Switch between photo and video") { photoMode = !photoMode }
                    Box(Modifier.size(80.dp).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape).semantics { contentDescription = if (recording) "Stop recording" else if (count > 0) "Cancel timer" else if (photoMode) "Take photo" else "Start recording" }.clickable(!finishing, role = Role.Button) { if (recording) stop() else if (count > 0) count = 0 else if (timer > 0) count = timer else go() }, Alignment.Center) {
                        if (finishing) CircularProgressIndicator(color = Color.White) else Box(Modifier.size(if (recording) 30.dp else 64.dp).clip(RoundedCornerShape(if (recording) 8.dp else 32.dp)).background(if (photoMode) Color.White else Red))
                    }
                    val step = SIZES.minBy { kotlin.math.abs(it.second - size) }
                    SideButton(Icons.Rounded.AspectRatio, "Size ${step.first}", idle && !isFace, "Change size") { size = SIZES[(SIZES.indexOf(step) + 1) % SIZES.size].second }
                }
            }
        }
    }

    if (count > 0) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("$count", fontSize = 150.sp, fontWeight = FontWeight.Black, color = Color.White) }
    if (flash) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = .6f)))
    if (music) ModalBottomSheet({ music = false }, containerColor = Paper) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 0.dp, 20.dp, 32.dp), Arrangement.spacedBy(8.dp)) {
            Text("Add music", style = Title)
            @Composable fun row(id: String?, name: String, mood: String) { val on = id == trackId; val ink = if (on) Color.White else Ink
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) Violet else Color.White).clickable { trackId = id }.padding(16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (id == null) Icons.Rounded.MusicOff else if (on) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow, null, tint = if (on) Color.White else Violet); Spacer(Modifier.width(14.dp)); Text(name, Modifier.weight(1f), color = ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(mood, color = if (on) Color.White else Mist, fontSize = 14.sp)
                }
            }
            BigButton(if (opening) "Opening…" else "Use a song from this phone", Modifier.fillMaxWidth().padding(vertical = 6.dp), Lilac, Violet, Icons.Rounded.LibraryMusic, enabled = !opening) { pickSong.launch(arrayOf("audio/*")) }
            row(null, "No music", ""); phoneTrack?.let { row(it.id, it.name, it.mood) }
            Text("Meme music", Modifier.padding(top = 10.dp), color = Mist, fontWeight = FontWeight.Bold); MEME_TRACKS.forEach { row(it.id, it.name, it.mood) }
            Text("More beats", Modifier.padding(top = 10.dp), color = Mist, fontWeight = FontWeight.Bold); TRACKS.forEach { row(it.id, it.name, it.mood) }
        }
    }
}

private enum class Tray(val label: String) { FILTERS("Filters"), MOVES("Moves"), SOUNDS("Sounds") }
private val SIZES = listOf("S" to .65f, "M" to 1f, "L" to 1.5f)
private val Glass = Color(0x73000000)
private val Red = Color(0xFFFF3B4E)

@Composable private fun RailButton(icon: ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) =
    Column(Modifier.width(60.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(25.dp), tint = if (on) Sun else Color.White)
        Text(label, color = if (on) Sun else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }

/** The buttons either side of the shutter. They keep their place, unseen, while filming. */
@Composable private fun SideButton(icon: ImageVector, label: String, shown: Boolean, action: String, onClick: () -> Unit) =
    Column(Modifier.width(72.dp).graphicsLayer { alpha = if (shown) 1f else 0f }.clip(RoundedCornerShape(16.dp)).clickable(shown, action, Role.Button, onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(28.dp), tint = Color.White); Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }

@Composable private fun Chip(text: String, on: Boolean, icon: ImageVector? = null, onClick: () -> Unit) =
    Row(Modifier.clip(CircleShape).background(if (on) Color.White else Color(0xFF2C2A36)).clickable(role = Role.Button, onClick = onClick).padding(18.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) {
        val ink = if (on) Violet else Color.White
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = Sun); Spacer(Modifier.width(6.dp)) }
        Text(text, color = ink, fontWeight = FontWeight.ExtraBold)
    }

/** Feeds phone rotation to the engine so the character stays put in the room while the camera turns. */
@Composable private fun MotionSensor(engine: GlEngine) {
    val context = LocalContext.current
    DisposableEffect(engine) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { val m = FloatArray(16); SensorManager.getRotationMatrixFromVector(m, e.values); engine.rotation = m }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
}

@Composable private fun CameraFeed(engine: GlEngine, front: Boolean, faces: Boolean, onCamera: (Camera?) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    LaunchedEffect(front, faces) {
        val provider = ProcessCameraProvider.awaitInstance(context)
        fun selector(w: Int, h: Int) = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy(Size(w, h), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
        val want = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        // Left alone, many phones drop to 15 frames a second indoors. Ask for the steadiest range that tops out at 30.
        val rate = runCatching { provider.getCameraInfo(want).supportedFrameRateRanges }.getOrNull().orEmpty().filter { it.upper == 30 }.maxByOrNull { it.lower }
        val preview = Preview.Builder().setResolutionSelector(selector(1280, 720)).apply { if (rate != null) setTargetFrameRate(rate) }.build().apply { setSurfaceProvider(ContextCompat.getMainExecutor(context), engine::provideCamera) }
        val cases = ArrayList<UseCase>().apply { add(preview) }
        val tracker = if (faces) FaceTracker({ front }) { engine.face = it } else null
        if (tracker != null) cases += ImageAnalysis.Builder().setResolutionSelector(selector(640, 360)).build().apply { setAnalyzer(executor, tracker) }
        try {
            if (!provider.hasCamera(want)) { onError("This phone doesn't have a ${if (front) "front" else "back"} camera."); return@LaunchedEffect }
            provider.unbindAll()
            onCamera(provider.bindToLifecycle(owner, want, *cases.toTypedArray()))
            kotlinx.coroutines.awaitCancellation()
        } catch (e: IllegalArgumentException) { onError("The camera couldn't start. Close other camera apps and try again.") }
        finally { provider.unbind(*cases.toTypedArray()); tracker?.close(); onCamera(null) }
    }
}

@Composable private fun Joystick(modifier: Modifier, onMove: (Float, Float) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(Unit) { onDispose { onMove(0f, 0f) } }
    Box(modifier.size(100.dp).clip(CircleShape).background(Glass).border(2.dp, Color(0x59FFFFFF), CircleShape).pointerInput(Unit) {
        val r = this.size.width / 2f * .62f
        fun end() { knob = Offset.Zero; onMove(0f, 0f) }
        fun at(p: Offset) { val d = p - Offset(this.size.width / 2f, this.size.height / 2f); val l = d.getDistance(); knob = if (l > r) d * (r / l) else d; onMove(knob.x / r, -knob.y / r) }
        detectDragGestures({ at(it) }, ::end, ::end) { c, _ -> c.consume(); at(c.position) }
    }, Alignment.Center) {
        Box(Modifier.offset { IntOffset(knob.x.toInt(), knob.y.toInt()) }.size(44.dp).clip(CircleShape).background(Color.White), Alignment.Center) { Icon(Icons.Rounded.OpenWith, "Move the character", tint = Violet) }
    }
}
