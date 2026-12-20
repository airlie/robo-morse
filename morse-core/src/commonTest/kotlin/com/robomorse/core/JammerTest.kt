package com.robomorse.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JammerTest {
    @Test
    fun hitsBeatJammersAndMissesCostShields() {
        val h = JammerGame("KMR".toList(), kotlin.random.Random(2))
        val first = h.maxHp
        repeat(first - 1) { val c = h.next(); assertEquals(JammerGame.Outcome.HIT, h.answer(c, c)) }
        val c = h.next()
        assertEquals(JammerGame.Outcome.BEATEN, h.answer(c, c))
        assertEquals(2, h.level)
        assertEquals(1, h.beaten)
        assertTrue(h.maxHp > first)
        assertTrue(h.chargeMs < JammerGame.chargeMs(1))
        // misses
        assertEquals(JammerGame.Outcome.MISS, h.answer(h.next(), null))
        assertEquals(JammerGame.Outcome.MISS, h.answer('K', 'M'))
        assertEquals(JammerGame.Outcome.OVER, h.answer('K', null))
        assertTrue(h.over)
        assertEquals(first, h.hits)
    }

    @Test
    fun neverTheSameTwiceAndSpeedHasAFloor() {
        val g = JammerGame("KM".toList(), kotlin.random.Random(3))
        val seq = (1..200).map { g.next() }
        seq.zipWithNext().forEach { (a, b) -> assertTrue(a != b) }
        assertEquals(1200, JammerGame.chargeMs(50))
        assertEquals(16, JammerGame.maxHp(50))
    }
}
