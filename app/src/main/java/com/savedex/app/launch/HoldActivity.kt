package com.savedex.app.launch

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/**
 * A see-through window over an emulator that is opening. Android only lets an app with a visible window start
 * another one, and [EmulatorLauncher] has to start some emulators twice: first the emulator, then the game.
 */
class HoldActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handler.postDelayed(::finish, LONGEST_MS)
    }

    /** The game is in front. */
    override fun onStop() {
        super.onStop()
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private companion object {
        const val LONGEST_MS = 3_000L
    }
}
