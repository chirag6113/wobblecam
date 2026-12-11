package com.wobblecam.app

import android.app.Application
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.AndroidViewModel
import com.wobblecam.app.ui.*
import java.io.File

sealed interface Screen {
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
    val stack = mutableStateListOf<Screen>(if (store.introDone) Screen.Home else Screen.Intro)
    fun go(s: Screen) { stack.add(s) }
    fun swap(s: Screen) { stack[stack.lastIndex] = s }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex); stack[0] = Screen.Home }
    fun intro() { while (stack.size > 1) stack.removeAt(stack.lastIndex); stack[0] = Screen.Intro }
}

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        Catalog.load(applicationContext)
        Thumbs.load(applicationContext)
        setContent {
            WobbleTheme {
                BackHandler(model.stack.size > 1) { model.back() }
                Box(Modifier.fillMaxSize().background(Ink)) {
                    AnimatedContent(model.stack.last(), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { s ->
                        when (s) {
                            Screen.Intro -> IntroScreen { model.store.introDone = true; model.home() }
                            Screen.Home -> HomeScreen(model::go)
                            is Screen.Choose -> ChooseScreen(s.category, model::back) { model.go(Screen.Record(it)) }
                            is Screen.Record -> RecordScreen(s.filterId, model.store, model::back) { take, id -> model.go(Screen.Review(take, id)) }
                            is Screen.Review -> ReviewScreen(s.take, model.store, model::back) { file, ok -> model.swap(Screen.Done(file, ok, s.filterId)) }
                            is Screen.Done -> DoneScreen(s, model.store, model::home) { model.home(); model.go(Screen.Record(it)) }
                            Screen.Collection -> CollectionScreen(model.store, model::back, { model.go(Screen.Watch(it)) }) { model.swap(Screen.Choose(Category.ALL)) }
                            is Screen.Watch -> WatchScreen(s.video, model.store, model::back)
                            Screen.Trending -> TrendingScreen(model::back) { model.go(Screen.Record(it)) }
                            Screen.Settings -> SettingsScreen(model::back, model::intro)
                        }
                    }
                }
            }
        }
    }
}
