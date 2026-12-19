package com.robomorse.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * An outline while this (or something inside it) has keyboard focus. Sliders show no sign of
 * focus on their own, so with a hardware keyboard you couldn't tell which one the arrows move.
 */
fun Modifier.focusOutline(): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val colour = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent
    onFocusChanged { focused = it.hasFocus }.border(2.dp, colour, RoundedCornerShape(12.dp))
}
