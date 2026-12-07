package dev.boomgar.lifetap

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.boomgar.lifetap.model.Game

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("table", MODE_PRIVATE) }
    private var game by mutableStateOf(Game.create())
    private var panel by mutableStateOf<Panel?>(null)

    private fun change(next: Game) {
        if (next == game) return
        game = next
        prefs.edit { putString("game", next.encode()) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        immersive()
        prefs.getString("game", null)?.let { saved ->
            runCatching { Game.decode(saved) }
                .onSuccess { game = it }
                .onFailure {
                    prefs.edit { putString("unreadable", saved) }
                    android.util.Log.w("LifeTap", "Could not restore table", it)
                }
        }
        setContent {
            MaterialTheme(
                colorScheme =
                    darkColorScheme(
                        primary = Color(0xFFA1F8DA),
                        onPrimary = Color(0xFF073C33),
                        surface = Color(0xFF191C20),
                        surfaceContainerHigh = Color(0xFF22262B),
                    )
            ) {
                AndroidView(
                    factory = { TableView(it, { game }, ::change) { next -> panel = next } },
                    modifier = Modifier.fillMaxSize(),
                    update = { it.sync(game, panel != null) },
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
