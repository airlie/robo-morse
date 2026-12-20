package com.robomorse.app

import androidx.compose.ui.input.key.KeyEvent

/**
 * A steady clock in milliseconds, the same one the tone player reports sound times on and
 * key presses are stamped with, so answer times can be measured against the sound.
 */
expect fun uptimeMs(): Long

/** When a key event happened, on the [uptimeMs] clock. */
expect val KeyEvent.timeMs: Long

/** True for the automatic repeats of a held key. */
expect val KeyEvent.isRepeat: Boolean
