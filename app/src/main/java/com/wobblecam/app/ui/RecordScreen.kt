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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wobblecam.app.*
import com.wobblecam.app.gl.GlEngine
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
    var size by rememberSaveable { mutableFloatStateOf(1f) }
    var anim by remember { mutableStateOf<Move?>(null) }
    var sheet by remember { mutableStateOf<String?>(null) }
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
    LaunchedEffect(trackId) {
        val t = TRACKS.find { it.id == trackId }
        if (t == null) player.stop() else { val pcm = withContext(Dispatchers.Default) { Music.pcm(t) }; player.play(pcm) }
    }

    fun start() {
        if (recording || finishing) return
        scope.launch {
            val music = TRACKS.find { it.id == trackId }?.let { withContext(Dispatchers.Default) { Music.pcm(it) } }
            val useMic = mic && context.allowed(Manifest.permission.RECORD_AUDIO)
            runCatching {
                withContext(Dispatchers.IO) { Recorder(store.tempFile(), 720, 1280, useMic, music).also { it.start(); engine.startEncoding(it.surface, 720, 1280) } }
            }.onSuccess { recorder = it; startedAt = System.currentTimeMillis(); if (music != null) player.play(music) }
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

    fun shoot() = engine.takePhoto { photo ->
        scope.launch {
            flash = true
            val saved = withContext(Dispatchers.IO) { runCatching { store.savePhoto(photo) }.getOrNull() }
            flash = false
            notice = when { saved == null -> "Couldn't save the photo. Free up some storage and try again."; saved.second -> "Photo saved to your gallery and Collection"; else -> "Photo saved to your Collection" }
        }
    }
    fun go() { if (photoMode) shoot() else start() }
    LaunchedEffect(count) { if (count > 0) { delay(1000); if (count == 1) { count = 0; go() } else count-- } }

    BackHandler(recording || count > 0) { if (count > 0) count = 0 else stop() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { count = 0; stop(0); player.stop(); effects.stop() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { TRACKS.find { it.id == trackId }?.let { t -> scope.launch { player.play(withContext(Dispatchers.Default) { Music.pcm(t) }) } } }
    val activity = LocalActivity.current
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); player.stop(); effects.stop() }
    }
    val askMic = rememberLauncherForActivityResult(RequestPermission()) { mic = it; if (!it) notice = "Microphone is off. You can allow it in phone settings." }

    Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        // The preview is exactly what gets recorded: 9:16, nothing cropped later.
        Box(Modifier.align(Alignment.TopCenter).aspectRatio(9f / 16f, matchHeightConstraintsFirst = false)) {
            EngineView(engine, Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ -> size = (size * zoom).coerceIn(.4f, 2.4f); engine.extraYaw += pan.x * .4f }
            })
            if (!isFace) VerticalSlider(size, { size = it }, Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 128.dp))
        }

        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!recording) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
            Spacer(Modifier.weight(1f))
            if (recording) Text("%d:%02d".format(seconds / 60, seconds % 60), Modifier.clip(CircleShape).background(Coral).padding(16.dp, 8.dp), color = Ink, fontWeight = FontWeight.Black)
            else Row(Modifier.height(48.dp).widthIn(max = 168.dp).clip(CircleShape).background(if (trackId != null) Lime else Color(0x99110C2E)).clickable(role = Role.Button) { sheet = "music" }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                val ink = if (trackId != null) Ink else Color.White
                Icon(Icons.Rounded.MusicNote, null, tint = ink); Spacer(Modifier.width(6.dp))
                Text(TRACKS.find { it.id == trackId }?.name ?: "Add music", color = ink, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.weight(1f))
            if (!recording) RoundButton(if (mic) Icons.Rounded.Mic else Icons.Rounded.MicOff, if (mic) "Turn mic off" else "Turn mic on") {
                if (mic) mic = false else if (context.allowed(Manifest.permission.RECORD_AUDIO)) mic = true else askMic.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        if (!recording) Column(Modifier.align(Alignment.TopEnd).padding(top = 72.dp, end = 12.dp), Arrangement.spacedBy(10.dp)) {
            RoundButton(Icons.Rounded.Cameraswitch, "Flip camera") { front = !front }
            Box(Modifier.size(48.dp).clip(CircleShape).background(if (timer > 0) Lime else Color(0x99110C2E)).clickable(role = Role.Button) { timer = TIMERS[(TIMERS.indexOf(timer) + 1) % TIMERS.size] }, Alignment.Center) {
                if (timer > 0) Text("${timer}s", color = Ink, fontWeight = FontWeight.Black) else Icon(Icons.Rounded.Timer, "Timer off")
            }
            if (hasTorch) RoundButton(if (torch) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff, "Flash", active = torch) { torch = !torch; camera?.cameraControl?.enableTorch(torch) }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 14.dp)) {
            (notice ?: if (showLost) "${filter.name} is out of view. Tap Bring back." else null)?.let { Text(it, Modifier.align(Alignment.CenterHorizontally).padding(24.dp, 10.dp).clip(RoundedCornerShape(16.dp)).background(Ink).padding(16.dp, 10.dp), textAlign = TextAlign.Center) }
            (filter.effect as? Effect.Character)?.let { e ->
                Joystick(Modifier.padding(start = 18.dp, bottom = 14.dp)) { x, y -> engine.joyX = x; engine.joyY = y }
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(e.moves) { a -> val on = a == anim
                        Text(a.label, Modifier.clip(CircleShape).background(if (on) Lime else Color(0xB3110C2E)).clickable(role = Role.Button) {
                            engine.play(a); anim = if (on) null else a
                            if (!on) (if (e.pack != null) e.pack.sound(a) else Sounds.forMove(a.anim))?.let { effects.play(it, loop = false); recorder?.addSound(it) }
                        }.padding(18.dp, 13.dp), color = if (on) Ink else Color.White, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp).graphicsLayer { alpha = if (recording) 0f else 1f }) {
                for (photo in listOf(false, true)) Text(if (photo) "Photo" else "Video", Modifier.clip(CircleShape).clickable(!recording && count == 0, role = Role.Tab) { photoMode = photo }.padding(16.dp, 8.dp), color = if (photo == photoMode) Lime else Color.White, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.width(76.dp).graphicsLayer { alpha = if (recording) .3f else 1f }.clickable(!recording, "Change filter") { sheet = "filters" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    FilterArt(filter, Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Color(filter.color)).padding(4.dp))
                    Text(filter.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(84.dp).border(5.dp, Color.White, CircleShape).padding(10.dp).clip(CircleShape).semantics { contentDescription = if (recording) "Stop recording" else if (count > 0) "Cancel timer" else if (photoMode) "Take photo" else "Start recording" }.clickable(!finishing, role = Role.Button) { if (recording) stop() else if (count > 0) count = 0 else if (timer > 0) count = timer else go() }, Alignment.Center) {
                    if (finishing) CircularProgressIndicator(color = Lime) else Box(Modifier.size(if (recording) 32.dp else 64.dp).clip(RoundedCornerShape(if (recording) 9.dp else 32.dp)).background(if (photoMode) Color.White else Coral))
                }
                Column(Modifier.width(76.dp).graphicsLayer { alpha = if (isFace) 0f else 1f }.clickable(!isFace, "Bring the character back") { engine.resetPosition() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(if (showLost) Lime else InkSoft), Alignment.Center) { Icon(Icons.Rounded.CenterFocusStrong, null, tint = if (showLost) Ink else Color.White) }
                    Text("Bring back", fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }

    if (count > 0) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("$count", fontSize = 150.sp, fontWeight = FontWeight.Black, color = Lime) }
    if (flash) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = .6f)))
    if (sheet != null) ModalBottomSheet({ sheet = null }) {
        if (sheet == "filters") {
            Text("Change filter", Modifier.padding(horizontal = 20.dp), style = Title)
            LazyRow(contentPadding = PaddingValues(20.dp, 16.dp, 20.dp, 32.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(Catalog.all, key = { it.id }) { f -> FilterCard(f, Modifier.width(136.dp)) { if ((f.effect is Effect.Face) != isFace) front = f.effect is Effect.Face; filterId = f.id; sheet = null } }
            }
        } else Column(Modifier.padding(20.dp, 0.dp, 20.dp, 32.dp), Arrangement.spacedBy(10.dp)) {
            Text("Add music", style = Title)
            @Composable fun row(id: String?, name: String, mood: String) { val on = id == trackId; val ink = if (on) Ink else Color.White
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) Lime else Ink).clickable { trackId = id }.padding(18.dp, 15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (id == null) Icons.Rounded.MusicOff else Icons.Rounded.MusicNote, null, tint = ink); Spacer(Modifier.width(14.dp)); Text(name, Modifier.weight(1f), color = ink, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text(mood, color = if (on) Ink else Mist)
                }
            }
            row(null, "No music", ""); TRACKS.forEach { row(it.id, it.name, it.mood) }
        }
    }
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
    Box(modifier.size(112.dp).clip(CircleShape).background(Color(0x66110C2E)).border(2.dp, Color(0x66FFFFFF), CircleShape).pointerInput(Unit) {
        val r = this.size.width / 2f * .62f
        fun end() { knob = Offset.Zero; onMove(0f, 0f) }
        fun at(p: Offset) { val d = p - Offset(this.size.width / 2f, this.size.height / 2f); val l = d.getDistance(); knob = if (l > r) d * (r / l) else d; onMove(knob.x / r, -knob.y / r) }
        detectDragGestures({ at(it) }, ::end, ::end) { c, _ -> c.consume(); at(c.position) }
    }, Alignment.Center) {
        Box(Modifier.offset { IntOffset(knob.x.toInt(), knob.y.toInt()) }.size(48.dp).clip(CircleShape).background(Lime), Alignment.Center) { Icon(Icons.Rounded.OpenWith, "Move the character", tint = Ink) }
    }
}

@Composable private fun VerticalSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier) {
    Slider(value, onChange, modifier.graphicsLayer { rotationZ = -90f }.layout { m, c ->
        val p = m.measure(Constraints.fixedWidth(170.dp.roundToPx()).copy(maxHeight = c.maxHeight))
        layout(p.height, p.width) { p.place(-(p.width - p.height) / 2, (p.width - p.height) / 2) }
    }, valueRange = .4f..2.4f)
}
