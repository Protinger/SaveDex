package com.savedex.app.display

import android.view.KeyEvent
import kotlin.math.abs

/** Keys that must reach the interactive screen whichever window has focus. */
internal fun isGamepadKey(keyCode: Int): Boolean = when (keyCode) {
    KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER,
    KeyEvent.KEYCODE_NUMPAD_ENTER,
    KeyEvent.KEYCODE_BUTTON_A,
    KeyEvent.KEYCODE_BUTTON_B,
    KeyEvent.KEYCODE_BUTTON_X,
    KeyEvent.KEYCODE_BUTTON_Y,
    KeyEvent.KEYCODE_BUTTON_L1,
    KeyEvent.KEYCODE_BUTTON_R1,
    KeyEvent.KEYCODE_BUTTON_L2,
    KeyEvent.KEYCODE_BUTTON_R2,
    KeyEvent.KEYCODE_BUTTON_THUMBL,
    KeyEvent.KEYCODE_BUTTON_THUMBR,
    KeyEvent.KEYCODE_BUTTON_START,
    KeyEvent.KEYCODE_BUTTON_SELECT,
    -> true
    else -> false
}

/**
 * Decides who gets each half of a key press. The owner is fixed on DOWN (app shortcut or views),
 * so a view never sees half a press and B never goes back twice.
 */
internal class GamepadRouter {
    private enum class Owner { APP, VIEWS }

    private val pressed = HashMap<Int, Owner>()

    /**
     * @param app offers the original event to the app's shortcut handler.
     * @param views sends a key code to the interactive window; `cancel` marks an aborted press.
     */
    fun route(
        keyCode: Int,
        isDown: Boolean,
        isCanceled: Boolean,
        app: () -> Boolean,
        views: (keyCode: Int, cancel: Boolean) -> Unit,
        back: () -> Unit,
    ) {
        val isBack = keyCode == KeyEvent.KEYCODE_BUTTON_B
        val viewCode = if (keyCode == KeyEvent.KEYCODE_BUTTON_A) KeyEvent.KEYCODE_DPAD_CENTER else keyCode

        if (isDown) {
            val owner = pressed[keyCode]
            if (app()) {
                if (owner == null) pressed[keyCode] = Owner.APP
                return
            }
            if (owner == Owner.APP) return
            pressed[keyCode] = Owner.VIEWS
            if (!isBack) views(viewCode, false)
            return
        }

        val owner = pressed.remove(keyCode)
        val handled = app()
        if (owner != Owner.VIEWS) return
        when {
            isBack -> if (!handled && !isCanceled) back()
            else -> views(viewCode, handled || isCanceled)
        }
    }
}

/** Turns stick and hat positions into a single held d-pad direction, with hysteresis. */
internal class StickDirection {
    var keyCode: Int? = null
        private set

    fun update(x: Float, y: Float, hatX: Float, hatY: Float): Int? {
        val h = if (abs(hatX) > abs(x)) hatX else x
        val v = if (abs(hatY) > abs(y)) hatY else y

        val held = keyCode
        if (held != null) {
            val along = when (held) {
                KeyEvent.KEYCODE_DPAD_LEFT -> -h
                KeyEvent.KEYCODE_DPAD_RIGHT -> h
                KeyEvent.KEYCODE_DPAD_UP -> -v
                else -> v
            }
            val across = if (held == KeyEvent.KEYCODE_DPAD_LEFT || held == KeyEvent.KEYCODE_DPAD_RIGHT) v else h
            val turned = abs(across) >= PRESS && abs(across) > along + SWITCH_MARGIN
            if (along > RELEASE && !turned) return held
        }

        keyCode = when {
            maxOf(abs(h), abs(v)) < PRESS -> null
            abs(h) >= abs(v) -> if (h < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            else -> if (v < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
        }
        return keyCode
    }

    fun reset() {
        keyCode = null
    }

    private companion object {
        const val PRESS = 0.55f
        const val RELEASE = 0.35f
        const val SWITCH_MARGIN = 0.2f
    }
}
