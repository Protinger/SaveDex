package com.savedex.app.display

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window
import androidx.activity.OnBackPressedDispatcherOwner

private const val REPEAT_DELAY_MS = 400L
private const val REPEAT_INTERVAL_MS = 110L

/** Shared by both windows: sends gamepad input to whichever window holds the interactive pane. */
internal class HardwareInput(private val activity: Activity) {
    var onKeyEvent: (KeyEvent) -> Boolean = { false }

    /** The presentation window while it shows the interactive pane, null when the activity does. */
    var presentationTarget: () -> Window? = { null }

    private val router = GamepadRouter()
    private val stick = StickDirection()
    private val handler = Handler(Looper.getMainLooper())
    private var stickDownTime = 0L
    private var stickDeviceId = KeyCharacterMap.VIRTUAL_KEYBOARD
    private var stickRepeat = 0
    private var wakingKey: Int? = null

    private val repeater = object : Runnable {
        override fun run() {
            val code = stick.keyCode ?: return
            stickRepeat++
            sendStick(code, KeyEvent.ACTION_DOWN, stickRepeat)
            handler.postDelayed(this, REPEAT_INTERVAL_MS)
        }
    }

    fun handleKey(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return
        router.route(
            keyCode = event.keyCode,
            isDown = event.action == KeyEvent.ACTION_DOWN,
            isCanceled = event.isCanceled,
            app = { onKeyEvent(event) },
            views = { code, cancel -> sendToViews(event, code, cancel) },
            back = { (activity as? OnBackPressedDispatcherOwner)?.onBackPressedDispatcher?.onBackPressed() },
        )
    }

    /** Returns true for joystick movement, which also stops the system from synthesising its own d-pad keys. */
    fun handleMotion(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK) return false
        if (event.actionMasked != MotionEvent.ACTION_MOVE) return false

        val previous = stick.keyCode
        val next = stick.update(
            x = event.getAxisValue(MotionEvent.AXIS_X),
            y = event.getAxisValue(MotionEvent.AXIS_Y),
            hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X),
            hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y),
        )
        if (next == previous) return true

        handler.removeCallbacks(repeater)
        if (previous != null) sendStick(previous, KeyEvent.ACTION_UP, 0)
        if (next != null) {
            stickDownTime = SystemClock.uptimeMillis()
            stickDeviceId = event.deviceId
            stickRepeat = 0
            sendStick(next, KeyEvent.ACTION_DOWN, 0)
            handler.postDelayed(repeater, REPEAT_DELAY_MS)
        }
        return true
    }

    fun releaseStick() {
        handler.removeCallbacks(repeater)
        val held = stick.keyCode ?: return
        stick.reset()
        sendStick(held, KeyEvent.ACTION_UP, 0, KeyEvent.FLAG_CANCELED)
    }

    private fun sendStick(keyCode: Int, action: Int, repeat: Int, flags: Int = 0) {
        handleKey(
            KeyEvent(
                stickDownTime,
                SystemClock.uptimeMillis(),
                action,
                keyCode,
                repeat,
                0,
                stickDeviceId,
                0,
                flags,
                InputDevice.SOURCE_DPAD,
            ),
        )
    }

    private fun sendToViews(source: KeyEvent, keyCode: Int, cancel: Boolean) {
        val window = presentationTarget() ?: activity.window ?: return
        val decor = window.decorView
        val isDown = source.action == KeyEvent.ACTION_DOWN
        // After touching the screen nothing shows focus, so the first press only brings it back:
        // otherwise A would act on something the user cannot see is selected.
        if (wakingKey == keyCode && !(isDown && source.repeatCount == 0)) {
            if (!isDown) wakingKey = null
            return
        }
        wakingKey = null
        // Compose ignores focus in touch mode, and an unfocused window has not left it by itself.
        val waking = isDown && decor.isInTouchMode
        if (waking || !decor.hasFocus()) decor.requestFocusFromTouch()
        if (waking) {
            wakingKey = keyCode
            return
        }
        window.superDispatchKeyEvent(
            KeyEvent(
                source.downTime,
                source.eventTime,
                source.action,
                keyCode,
                source.repeatCount,
                source.metaState,
                source.deviceId,
                source.scanCode,
                if (cancel) source.flags or KeyEvent.FLAG_CANCELED else source.flags,
                source.source,
            ),
        )
    }
}
