package com.robomorse.app

import androidx.compose.ui.input.key.KeyEvent
import kotlinx.browser.window
import org.w3c.dom.events.KeyboardEvent

/** The page's high-resolution clock, which key events' time stamps also use. */
actual fun uptimeMs(): Long = window.performance.now().toLong()

actual val KeyEvent.timeMs: Long
    get() = (nativeKeyEvent as? KeyboardEvent)?.timeStamp?.toDouble()?.toLong() ?: uptimeMs()

actual val KeyEvent.isRepeat: Boolean
    get() = (nativeKeyEvent as? KeyboardEvent)?.repeat ?: false
