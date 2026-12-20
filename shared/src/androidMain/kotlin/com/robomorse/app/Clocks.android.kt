package com.robomorse.app

import android.os.SystemClock
import androidx.compose.ui.input.key.KeyEvent

actual fun uptimeMs(): Long = SystemClock.uptimeMillis()

actual val KeyEvent.timeMs: Long get() = nativeKeyEvent.eventTime

actual val KeyEvent.isRepeat: Boolean get() = nativeKeyEvent.repeatCount > 0
