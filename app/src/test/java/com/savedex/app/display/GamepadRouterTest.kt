package com.savedex.app.display

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GamepadRouterTest {

    private val router = GamepadRouter()
    private val log = mutableListOf<String>()

    private fun send(keyCode: Int, down: Boolean, handled: Boolean = false) {
        router.route(
            keyCode = keyCode,
            isDown = down,
            isCanceled = false,
            app = { handled },
            views = { code, cancel -> log += "${if (down) "down" else "up"}:$code${if (cancel) ":cancel" else ""}" },
            back = { log += "back" },
        )
    }

    @Test
    fun aReachesViewsAsCenterOnBothHalves() {
        send(KeyEvent.KEYCODE_BUTTON_A, down = true)
        send(KeyEvent.KEYCODE_BUTTON_A, down = false)
        val center = KeyEvent.KEYCODE_DPAD_CENTER
        assertEquals(listOf("down:$center", "up:$center"), log)
    }

    @Test
    fun aPressOwnedByTheAppNeverReachesViews() {
        send(KeyEvent.KEYCODE_BUTTON_A, down = true, handled = true)
        send(KeyEvent.KEYCODE_BUTTON_A, down = false)
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun bGoesBackOncePerPress() {
        send(KeyEvent.KEYCODE_BUTTON_B, down = true)
        send(KeyEvent.KEYCODE_BUTTON_B, down = true)
        send(KeyEvent.KEYCODE_BUTTON_B, down = false)
        send(KeyEvent.KEYCODE_BUTTON_B, down = false)
        assertEquals(listOf("back"), log)
    }

    @Test
    fun releaseConsumedByTheAppCancelsThePressInViews() {
        send(KeyEvent.KEYCODE_DPAD_DOWN, down = true)
        send(KeyEvent.KEYCODE_DPAD_DOWN, down = false, handled = true)
        val code = KeyEvent.KEYCODE_DPAD_DOWN
        assertEquals(listOf("down:$code", "up:$code:cancel"), log)
    }

    @Test
    fun stickHoldsOneDirectionWithHysteresis() {
        val stick = StickDirection()
        assertNull(stick.update(0.4f, 0f, 0f, 0f))
        assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT, stick.update(0.8f, 0.1f, 0f, 0f))
        assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT, stick.update(0.4f, 0f, 0f, 0f))
        assertNull(stick.update(0.2f, 0f, 0f, 0f))
        assertEquals(KeyEvent.KEYCODE_DPAD_UP, stick.update(0f, 0f, 0f, -1f))
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, stick.update(-1f, 0f, 0f, 0f))
    }
}
