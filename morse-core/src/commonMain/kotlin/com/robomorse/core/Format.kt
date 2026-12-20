package com.robomorse.core

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

/** [this] rounded to [decimals] places, like "%.1f": works on every platform. */
fun Double.fixed(decimals: Int): String {
    val scale = 10.0.pow(decimals)
    val n = (abs(this) * scale).roundToLong()
    val sign = if (this < 0 && n != 0L) "-" else ""
    if (decimals == 0) return "$sign$n"
    val whole = n / scale.toLong()
    val frac = (n % scale.toLong()).toString().padStart(decimals, '0')
    return "$sign$whole.$frac"
}
