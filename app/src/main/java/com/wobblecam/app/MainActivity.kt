package com.wobblecam.app

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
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
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex); stack[0] = Screen.Home }
    fun intro() { while (stack.size > 1) stack.removeAt(stack.lastIndex); stack[0] = Screen.Intro }
}

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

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
                val dark = model.stack.last().let { it is Screen.Record || it == Screen.Splash }
                LaunchedEffect(dark) { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
                Box(Modifier.fillMaxSize().background(Paper)) {
                    AnimatedContent(model.stack.last(), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { s ->
                        when (s) {
                            Screen.Splash -> SplashScreen { if (model.stack.last() == Screen.Splash) model.swap(if (model.store.introDone) Screen.Home else Screen.Intro) }
                            Screen.Intro -> IntroScreen { model.store.introDone = true; model.home() }
                            Screen.Home -> { HomeScreen(model::go); NotesInvite(model.reminders, model.store) }
                            is Screen.Choose -> ChooseScreen(s.category, model::back) { model.go(Screen.Record(it)) }
                            is Screen.Record -> RecordScreen(s.filterId, model.store, model::back) { take, id -> model.go(Screen.Review(take, id)) }
                            is Screen.Review -> ReviewScreen(s.take, model.store, model::back) { file, ok -> model.swap(Screen.Done(file, ok, s.filterId)) }
                            is Screen.Done -> DoneScreen(s, model.store, model::home) { model.home(); model.go(Screen.Record(it)) }
                            Screen.Collection -> CollectionScreen(model.store, model::back, { model.go(Screen.Watch(it)) }) { model.swap(Screen.Choose(Category.ALL)) }
                            is Screen.Watch -> WatchScreen(s.video, model.store, model::back)
                            Screen.Trending -> TrendingScreen(model::back) { model.go(Screen.Record(it)) }
                            Screen.Settings -> SettingsScreen(model.reminders, model::back, model::intro)
                        }
                    }
                }
            }
        }
    }
}
