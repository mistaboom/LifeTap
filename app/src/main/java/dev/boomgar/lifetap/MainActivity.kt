package dev.boomgar.lifetap

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.boomgar.lifetap.model.Game

class MainActivity : ComponentActivity() {
    private val store by lazy { GameStore(getSharedPreferences("table", MODE_PRIVATE)) }
    private var game by mutableStateOf(Game.create())
    private var panel by mutableStateOf<Panel?>(null)
    private var selectedTheme by mutableStateOf(LifeTapTheme.default)

    private fun change(next: Game) {
        if (next == game) return
        game = next
        store.save(next)
    }

    private fun selectTheme(next: TableTheme) {
        if (next == selectedTheme) return
        selectedTheme = next
        store.saveTheme(next)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        immersive()
        game = store.load() ?: Game.create()
        selectedTheme = store.loadTheme()
        setContent {
            val theme = selectedTheme
            LaunchedEffect(theme) { window.setBackgroundDrawable(theme.base.toDrawable()) }
            LifeTapTheme(theme) {
                AndroidView(
                    factory = { context ->
                        TableView(context, { game }, ::change) { next -> panel = next }
                            .apply {
                                onThemeChange = ::selectTheme
                                preferences = store.loadPreferences()
                                onPreferencesChange = store::savePreferences
                            }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = {
                        it.theme = theme
                        it.sync(game, panel != null)
                    },
                )
                panel?.let { current ->
                    key(current) { TableDialog(current, game, ::change) { panel = it } }
                }
            }
        }
    }

    private fun immersive() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }
}
