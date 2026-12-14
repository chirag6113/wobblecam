package com.wobblecam.app

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import com.wobblecam.app.notify.Reminders
import com.wobblecam.app.ui.*
import java.io.File

sealed interface Screen {
    data object Splash : Screen
    data object Intro : Screen
    data object Home : Screen
    data class Choose(val category: Category) : Screen
    data class Record(val filterId: String) : Screen
    data class Review(val take: File, val filterId: String) : Screen
    data class Done(val video: File, val inGallery: Boolean, val filterId: String) : Screen
    data object Collection : Screen
    data class Watch(val video: File) : Screen
    data object Trending : Screen
    data object Settings : Screen
}

class AppModel(app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    val reminders = Reminders(app)
    val stack = mutableStateListOf<Screen>(Screen.Splash)
    fun go(s: Screen) { stack.add(s) }
    fun swap(s: Screen) { stack[stack.lastIndex] = s }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** The four main pages sit side by side: Back always leads to Home. */
    fun tab(s: Screen) { home(); if (s != Screen.Home) go(s) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex); stack[0] = Screen.Home }
    fun intro() { while (stack.size > 1) stack.removeAt(stack.lastIndex); stack[0] = Screen.Intro }
}

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    /** Short side of the whole screen in dp. While the app is shown upright in the middle of a wide screen, its own window says too little. */
    @Suppress("DEPRECATION")
    private fun shortestSide(): Float {
        val m = DisplayMetrics(); getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m)
        return minOf(m.widthPixels, m.heightPixels) / m.density
    }

    override fun onStart() { super.onStart(); model.reminders.opened() }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); openFrom(intent) }

    /** A tapped notification goes straight to filming with the character who sent it. */
    private fun openFrom(intent: Intent?) {
        val id = intent?.getStringExtra(Reminders.OPEN) ?: return
        intent.removeExtra(Reminders.OPEN)
        // Never throw away a video that hasn't been saved yet, and let a first visit see the welcome pages.
        if (!model.store.introDone || model.stack.any { it is Screen.Review } || Catalog.all.none { it.id == id }) return
        if (model.stack.last() == Screen.Record(id)) return
        model.home(); model.go(Screen.Record(id))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        Catalog.load(applicationContext)
        Thumbs.load(applicationContext)
        if (savedInstanceState == null) openFrom(intent)
        setContent {
            WobbleTheme {
                BackHandler(model.stack.size > 1) { model.back() }
                val top = model.stack.last()
                val film = top is Screen.Record
                // Tablets and unfolded phones may be turned. Phones stay upright, and so does the camera.
                val small = LocalConfiguration.current.let { remember(it) { shortestSide() < 600 } }
                LaunchedEffect(film, small) { requestedOrientation = if (film || small) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
                LaunchedEffect(top) { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !film; isAppearanceLightNavigationBars = !film } }
                BoxWithConstraints(Modifier.fillMaxSize().background(Color.White)) {
                    CompositionLocalProvider(LocalWin provides Win(maxWidth, maxHeight)) {
                        AnimatedContent(top, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "screen") { s ->
                            when (s) {
                                Screen.Splash -> SplashScreen { if (model.stack.last() == Screen.Splash) model.swap(if (model.store.introDone) Screen.Home else Screen.Intro) }
                                Screen.Intro -> IntroScreen { model.store.introDone = true; model.home() }
                                Screen.Home -> { HomeScreen(model.store, model::go); NotesInvite(model.reminders, model.store) }
                                is Screen.Choose -> ChooseScreen(s.category) { model.go(Screen.Record(it)) }
                                is Screen.Record -> RecordScreen(s.filterId, model.store, model::back) { take, id -> model.swap(Screen.Record(id)); model.go(Screen.Review(take, id)) }
                                is Screen.Review -> ReviewScreen(s.take, model.store, model::back) { file, ok -> model.swap(Screen.Done(file, ok, s.filterId)) }
                                is Screen.Done -> DoneScreen(s, model.store, model::home) { model.home(); model.go(Screen.Record(it)) }
                                Screen.Collection -> CollectionScreen(model.store, { model.go(Screen.Watch(it)) }) { model.go(Screen.Record(filtersIn(Category.VIRAL).first().id)) }
                                is Screen.Watch -> WatchScreen(s.video, model.store, model::back)
                                Screen.Trending -> TrendingScreen { model.go(Screen.Record(it)) }
                                Screen.Settings -> SettingsScreen(model.reminders, model.store, model::back, { model.tab(Screen.Collection) }, model::intro)
                            }
                        }
                        val tab = Tab.of(top); val wide = LocalWin.current.wide
                        AnimatedVisibility(tab != null, Modifier.align(if (wide) Alignment.CenterStart else Alignment.BottomCenter), fadeIn(tween(220)), fadeOut(tween(160))) {
                            var shown by remember { mutableStateOf(tab ?: Tab.HOME) }; if (tab != null) shown = tab
                            TabBar(shown, { if (it != tab) model.tab(it.screen) }, { model.go(Screen.Record(filtersIn(Category.VIRAL).first().id)) }, Modifier.safeDrawingPadding())
                        }
                    }
                }
            }
        }
    }
}
