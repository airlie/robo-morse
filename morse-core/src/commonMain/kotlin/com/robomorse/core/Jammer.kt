package com.robomorse.core

import kotlin.math.pow
import kotlin.random.Random

/**
 * Beat the Jammer, a small game. A villain robot, the Jammer, keys a character; copy it
 * before its charge fills to fire it back. Each Jammer takes a few hits, and the next one
 * is tougher and charges faster. Three misses (wrong or too slow) and the game is over.
 *
 * Just for fun: answers here don't count towards your character stats.
 */
class JammerGame(private val chars: List<Char>, private val random: Random = Random.Default) {
    enum class Outcome { HIT, BEATEN, MISS, OVER }

    init {
        require(chars.isNotEmpty()) { "Nothing to play" }
    }

    /** Which Jammer this is, from 1. */
    var level = 1
        private set
    var hp = maxHp(1)
        private set
    var shields = SHIELDS
        private set
    var hits = 0
        private set
    /** Jammers beaten this game. */
    var beaten = 0
        private set
    val over: Boolean get() = shields <= 0
    val maxHp: Int get() = maxHp(level)
    /** How long after the signal ends before the Jammer's charge fills. */
    val chargeMs: Long get() = chargeMs(level)

    private var last: Char? = null
    private val missed = mutableListOf<Char>()

    /** The next character the Jammer sends; ones missed this game come back sooner. */
    fun next(): Char {
        val options = chars.filter { it != last }.ifEmpty { chars }
        val retry = missed.firstOrNull { it != last }
        val c = if (retry != null && random.nextDouble() < 0.5) retry.also { missed.remove(it) } else options.random(random)
        last = c
        return c
    }

    /** Scores an answer to [target]; [typed] is null if the charge filled first. */
    fun answer(target: Char, typed: Char?): Outcome {
        check(!over) { "Game over" }
        if (typed == target) {
            hits++
            hp--
            if (hp > 0) return Outcome.HIT
            beaten++
            level++
            hp = maxHp(level)
            return Outcome.BEATEN
        }
        shields--
        if (target !in missed) missed += target
        return if (over) Outcome.OVER else Outcome.MISS
    }

    companion object {
        const val SHIELDS = 3

        fun maxHp(level: Int): Int = (4 + 2 * level).coerceAtMost(16)

        fun chargeMs(level: Int): Long = (4000 * 0.85.pow(level - 1)).toLong().coerceAtLeast(1200)
    }
}
