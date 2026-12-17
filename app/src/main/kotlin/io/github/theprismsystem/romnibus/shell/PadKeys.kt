package io.github.theprismsystem.romnibus.shell

import android.view.KeyEvent
import io.github.theprismsystem.romnibus.core.view.PadButton

private val KEYS =
    mapOf(
        KeyEvent.KEYCODE_BUTTON_A to PadButton.A,
        KeyEvent.KEYCODE_BUTTON_B to PadButton.B,
        KeyEvent.KEYCODE_BUTTON_X to PadButton.X,
        KeyEvent.KEYCODE_BUTTON_Y to PadButton.Y,
        KeyEvent.KEYCODE_BUTTON_L1 to PadButton.L1,
        KeyEvent.KEYCODE_BUTTON_R1 to PadButton.R1,
        KeyEvent.KEYCODE_BUTTON_L2 to PadButton.L2,
        KeyEvent.KEYCODE_BUTTON_R2 to PadButton.R2,
        KeyEvent.KEYCODE_BUTTON_SELECT to PadButton.SELECT,
        KeyEvent.KEYCODE_BUTTON_START to PadButton.START,
        KeyEvent.KEYCODE_DPAD_UP to PadButton.UP,
        KeyEvent.KEYCODE_DPAD_DOWN to PadButton.DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT to PadButton.LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT to PadButton.RIGHT,
    )

/** The buttons that act on Android's repeats while held: only the D-pad. */
internal val REPEATING = setOf(PadButton.UP, PadButton.DOWN, PadButton.LEFT, PadButton.RIGHT)

/** The controller button [keyCode] names, or null for any other key. */
fun padButtonOf(keyCode: Int): PadButton? = KEYS[keyCode]
