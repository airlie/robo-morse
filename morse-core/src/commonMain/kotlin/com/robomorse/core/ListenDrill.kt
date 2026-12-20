package com.robomorse.core

import kotlin.random.Random

/**
 * Listen along: hands-free and eyes-free, a character (or two) plays and its name is
 * spoken, for when you're doing something else.
 *
 * The default order is sound first, then a pause, then the name. The pause turns each
 * item into a small test: you name it in your head, then hear whether you were right,
 * which builds the link far faster than being told. Name first is there for anyone who
 * just wants to soak in a new character.
 *
 * Characters come from [chars], weighted towards ones with lower accuracy in [stats],
 * and never the same one twice running.
 */
class ListenDrill(
    private val chars: List<Char>,
    private val stats: Map<Char, ItemStats> = emptyMap(),
    private val random: Random = Random.Default,
) {
    init {
        require(chars.isNotEmpty()) { "Nothing to play" }
    }

    private var last: Char? = null

    /** The next [size] characters to play. */
    fun next(size: Int = 1): String = CharArray(size.coerceAtLeast(1)) { pick() }.concatToString()

    private fun weight(c: Char): Double {
        // Unknown characters count as weak; even well-known ones keep turning up.
        val acc = stats[c]?.takeIf { it.attempts > 0 }?.acc ?: 0.5
        return MIN_WEIGHT + (1 - acc.coerceIn(0.0, 1.0))
    }

    private fun pick(): Char {
        val options = chars.filter { it != last }.ifEmpty { chars }
        val weights = options.map(::weight)
        var r = random.nextDouble() * weights.sum()
        var chosen = options.last()
        for (i in options.indices) {
            r -= weights[i]
            if (r <= 0) { chosen = options[i]; break }
        }
        last = chosen
        return chosen
    }

    companion object {
        const val MIN_WEIGHT = 0.15

        /** How long to leave for naming [size] characters in your head. */
        fun thinkMs(size: Int): Long = (1400L + 600L * (size - 1)).coerceAtMost(3500L)

        /** How to say a character so text-to-speech gets it right. */
        fun spokenName(c: Char): String = when (c) {
            '.' -> "period"
            ',' -> "comma"
            '?' -> "question mark"
            '/' -> "slash"
            '=' -> "equals"
            '+' -> "plus"
            '-' -> "dash"
            '\'' -> "apostrophe"
            '!' -> "exclamation mark"
            '(' -> "open bracket"
            ')' -> "close bracket"
            ':' -> "colon"
            ';' -> "semicolon"
            '"' -> "quote"
            '@' -> "at"
            '&' -> "ampersand"
            else -> c.toString()
        }
    }
}

/**
 * Listen along's mix: each item is a kind chosen from [kinds], then a [ListenDrill]
 * pick for characters ([size] at a time) or a random word, abbreviation, Q code or
 * prosign, never the same item twice running.
 */
class ListenMix(
    private val drill: ListenDrill,
    private val random: Random = Random.Default,
) {
    private var last: String? = null

    fun next(kinds: Set<ListenKind>, size: Int): ListenItem {
        val k = kinds.ifEmpty { setOf(ListenKind.CHARACTERS) }.toList()
        repeat(5) {
            val item = when (val kind = k[random.nextInt(k.size)]) {
                ListenKind.CHARACTERS -> drill.next(size).let { s ->
                    ListenItem(s, s, s.map(ListenDrill::spokenName).joinToString(", "))
                }
                else -> ListenContent.random(kind, random)
            }
            if (item.sound != last || it == 4) {
                last = item.sound
                return item
            }
        }
        error("unreachable")
    }
}
