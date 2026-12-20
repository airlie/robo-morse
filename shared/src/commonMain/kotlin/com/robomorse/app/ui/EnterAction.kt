package com.robomorse.app.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type

/**
 * With a hardware keyboard, Enter on the screen itself (no button focused) runs the step's
 * main action: Start, Resume, Play again and so on. [action] returns that action, or null
 * when there isn't one. A focused button takes its own Enter first, so this never overrides it.
 */
fun Modifier.enterRuns(action: () -> (() -> Unit)?): Modifier = onKeyEvent { e ->
    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
    if (e.key != Key.Enter && e.key != Key.NumPadEnter) return@onKeyEvent false
    val run = action() ?: return@onKeyEvent false
    run()
    true
}

/** The number keys 1 to 9 (top row or keypad) as 0 to 8, or null. */
fun Key.digitIndex(): Int? {
    val top = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
    val pad = listOf(Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9)
    return top.indexOf(this).takeIf { it >= 0 } ?: pad.indexOf(this).takeIf { it >= 0 }
}
