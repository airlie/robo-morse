package com.robomorse.app.ui

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type

/**
 * With a hardware keyboard, Enter on the screen itself (no button focused) runs the step's
 * main action: Start, Resume, Play again and so on. [action] returns that action, or null
 * when there isn't one. A focused button takes its own Enter first, so this never overrides it.
 */
fun Modifier.enterRuns(action: () -> (() -> Unit)?): Modifier = onKeyEvent { e ->
    val code = e.nativeKeyEvent.keyCode
    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
    if (code != AndroidKeyEvent.KEYCODE_ENTER && code != AndroidKeyEvent.KEYCODE_NUMPAD_ENTER) return@onKeyEvent false
    val run = action() ?: return@onKeyEvent false
    run()
    true
}
