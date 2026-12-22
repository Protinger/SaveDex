package com.savedex.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.savedex.app.audio.GameSoundPlayer
import com.savedex.app.sprites.SpriteRepository
import com.savedex.app.ui.screens.AppRoot
import com.savedex.app.ui.theme.RenderBudget
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    @Inject
    lateinit var soundPlayer: GameSoundPlayer

    @Inject
    lateinit var spriteRepository: SpriteRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideSystemBars()
        RenderBudget.watch(window)
        setContent {
            AppRoot(
                vm = viewModel,
                soundPlayer = soundPlayer,
                sprites = spriteRepository,
                onExit = ::finish,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        soundPlayer.onForeground()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }

    override fun onStop() {
        soundPlayer.onBackground()
        viewModel.onLeave()
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
