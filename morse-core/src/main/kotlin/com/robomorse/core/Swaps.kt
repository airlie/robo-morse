package com.robomorse.core

/**
 * If [typed] is exactly [prompt] with two characters swapped everywhere (sent RRKK,
 * typed KKRR), returns that pair, in the order they first appear in the prompt.
 *
 * This is a labelling mix-up rather than a hearing one: the learner heard which sounds
 * were the same and which were different, but put the two names on the wrong sounds.
 * Both characters must be in the prompt, and nothing else may be wrong.
 */
fun mirrorSwap(prompt: String, typed: List<Char?>): Pair<Char, Char>? {
    if (prompt.length < 2 || typed.size != prompt.length || typed.any { it == null }) return null
    val wrong = prompt.indices.filter { typed[it] != prompt[it] }
    if (wrong.size < 2) return null
    val x = prompt[wrong.first()]
    val y = typed[wrong.first()]!!
    if (x == y || y !in prompt) return null
    val swapped = prompt.map { when (it) { x -> y; y -> x; else -> it } }
    return if (swapped == typed) {
        if (prompt.indexOf(x) < prompt.indexOf(y)) x to y else y to x
    } else null
}
